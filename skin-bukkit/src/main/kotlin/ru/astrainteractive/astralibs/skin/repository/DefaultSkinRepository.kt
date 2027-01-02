package ru.astrainteractive.astralibs.skin.repository

import java.util.UUID
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import ru.astrainteractive.astralibs.lifecycle.Lifecycle
import ru.astrainteractive.astralibs.skin.api.OnlineSkinReader
import ru.astrainteractive.astralibs.skin.api.SkinDiskStore
import ru.astrainteractive.astralibs.skin.api.SkinRepository
import ru.astrainteractive.astralibs.skin.api.SkinSource
import ru.astrainteractive.astralibs.skin.api.SkinSync
import ru.astrainteractive.astralibs.skin.api.SkinUpdateConsumer
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.astralibs.skin.model.SkinOwner
import ru.astrainteractive.astralibs.skin.model.SkinRepositoryConfig
import ru.astrainteractive.astralibs.skin.pipeline.RateLimitedErrorLogger
import ru.astrainteractive.astralibs.skin.pipeline.SkinLookupPipeline
import ru.astrainteractive.astralibs.skin.pipeline.StorageStageResult
import ru.astrainteractive.astralibs.skin.storage.SkinMemoryCache
import ru.astrainteractive.klibs.mikro.core.logging.JUtiltLogger
import ru.astrainteractive.klibs.mikro.core.logging.Logger

public class DefaultSkinRepository(
    fastSource: SkinSource,
    networkSource: SkinSource,
    onlineSkinReader: OnlineSkinReader,
    private val diskStore: SkinDiskStore?,
    ioDispatcher: CoroutineDispatcher,
    skinSync: SkinSync = SkinSync.Empty,
    private val config: SkinRepositoryConfig = SkinRepositoryConfig(),
    private val clockMillis: () -> Long = System::currentTimeMillis
) : SkinRepository,
    Logger by JUtiltLogger("AstraLibs-SkinRepository") {

    private val _revision = MutableStateFlow(0L)
    override val revision: StateFlow<Long> = _revision.asStateFlow()

    private val memoryCache = SkinMemoryCache(config = config)
    private val errorLogger = RateLimitedErrorLogger(
        interval = config.errorLogInterval,
        clockMillis = clockMillis,
        logger = this
    )
    private val scheduler = SkinRequestScheduler(ioDispatcher = ioDispatcher)
    private val pipeline = SkinLookupPipeline(
        fastSource = fastSource,
        networkSource = networkSource,
        onlineSkinReader = onlineSkinReader,
        diskStore = diskStore,
        memoryCache = memoryCache,
        config = config,
        clockMillis = clockMillis,
        errorLogger = errorLogger,
        onSkinChanged = ::incrementRevision
    )
    private val syncLifecycle: Lifecycle = skinSync.bind(SkinUpdateConsumer(::put))
    private val storageSignal = Channel<Unit>(Channel.CONFLATED)
    private val networkSignal = Channel<Unit>(Channel.CONFLATED)

    override val lifecycle: Lifecycle = Lifecycle.Lambda(
        onEnable = { enable() },
        onDisable = { disable() }
    )

    override fun findCached(uuid: UUID): PlayerSkin? {
        val now = clockMillis()
        return memoryCache.findFresh(uuid, now)
            ?: pipeline.findOnlineSkin(uuid)
            ?: memoryCache.findStale(uuid, now)
    }

    override fun request(requestKey: Any, owners: Collection<SkinOwner>) {
        val now = clockMillis()
        val pendingOwners = LinkedHashMap<UUID, SkinOwner>()
        owners.forEach { owner ->
            if (memoryCache.isFresh(owner.uuid, now)) return@forEach
            pendingOwners.putIfAbsent(owner.uuid, owner)
        }
        val result = scheduler.request(requestKey = requestKey, pendingOwners = pendingOwners)
        result.scopeToStart?.let(::launchWorkers)
        if (result.shouldSignalStorage) storageSignal.trySend(Unit)
        if (result.shouldSignalNetwork) networkSignal.trySend(Unit)
    }

    override fun cancelRequest(requestKey: Any) {
        scheduler.cancelRequest(requestKey)
    }

    override fun warmUp(owners: Collection<SkinOwner>) {
        if (owners.isEmpty()) return
        val now = clockMillis()
        val toQueue = ArrayList<SkinOwner>(owners.size)
        owners.forEach { owner ->
            if (memoryCache.isFresh(owner.uuid, now)) return@forEach
            toQueue.add(owner)
        }
        if (toQueue.isEmpty()) return
        val result = scheduler.warmUp(toQueue)
        result.scopeToStart?.let(::launchWorkers)
        if (result.shouldSignalStorage) storageSignal.trySend(Unit)
    }

    override fun put(uuid: UUID, skin: PlayerSkin) {
        val now = clockMillis()
        val result = memoryCache.putFresh(
            uuid = uuid,
            skin = skin,
            now = now,
            diskWriteThrottle = config.diskWriteThrottle
        )
        if (result.changed) {
            incrementRevision()
        }
        val shouldPersist = result.shouldPersist && diskStore != null
        if (!result.needsEviction && !shouldPersist) return
        val startResult = scheduler.ensureActiveScope()
        startResult.scopeToStart?.let(::launchWorkers)
        startResult.activeScope?.launch {
            if (result.needsEviction) {
                memoryCache.evictIfNeeded()
            }
            if (shouldPersist) {
                pipeline.persistToDisk(
                    uuid = uuid,
                    skin = skin,
                    updatedAtMillis = now,
                    expectedPersistTimestamp = result.persistedTimestamp
                )
            }
        }
    }

    private fun enable() {
        val startResult = scheduler.enable()
        startResult.scopeToStart?.let(::launchWorkers)
        syncLifecycle.onEnable()
        if (diskStore == null) return
        startResult.activeScope?.launch {
            pipeline.pruneDisk()
        }
    }

    private fun disable() {
        syncLifecycle.onDisable()
        scheduler.disable()?.cancel()
        storageSignal.tryReceive()
        networkSignal.tryReceive()
    }

    private fun launchWorkers(workerScope: SkinRequestScheduler.WorkerScope) {
        val storageCount = config.storageConcurrency.coerceAtLeast(1)
        val networkCount = config.networkConcurrency.coerceAtLeast(1)
        repeat(storageCount) {
            workerScope.scope.launch {
                storageWorkerLoop(workerScope.generation)
            }
        }
        repeat(networkCount) {
            workerScope.scope.launch {
                networkWorkerLoop(workerScope.generation)
            }
        }
    }

    private suspend fun storageWorkerLoop(scopeGeneration: Long) {
        while (currentCoroutineContext().isActive && scheduler.isCurrentScope(scopeGeneration)) {
            val now = clockMillis()
            val pollResult = scheduler.pollNextStorageTask(scopeGeneration) { uuid ->
                memoryCache.isFresh(uuid, now)
            }
            if (pollResult.hasMoreWork) {
                storageSignal.trySend(Unit)
            }
            val task = pollResult.task
            if (task == null) {
                if (!scheduler.isCurrentScope(scopeGeneration)) return
                storageSignal.receive()
                continue
            }
            processStorageTask(task = task, scopeGeneration = scopeGeneration)
        }
    }

    private suspend fun networkWorkerLoop(scopeGeneration: Long) {
        while (currentCoroutineContext().isActive && scheduler.isCurrentScope(scopeGeneration)) {
            val now = clockMillis()
            val pollResult = scheduler.pollNextNetworkTask(scopeGeneration) { uuid ->
                memoryCache.isFresh(uuid, now)
            }
            if (pollResult.hasMoreWork) {
                networkSignal.trySend(Unit)
            }
            val task = pollResult.task
            if (task == null) {
                if (!scheduler.isCurrentScope(scopeGeneration)) return
                networkSignal.receive()
                continue
            }
            processNetworkTask(task = task, scopeGeneration = scopeGeneration)
        }
    }

    private suspend fun processStorageTask(
        task: SkinRequestScheduler.StorageTask,
        scopeGeneration: Long
    ) {
        val uuid = task.owner.uuid
        var handedOffToNetwork = false
        var completedNormally = false
        try {
            when (val stageResult = pipeline.executeStorageStage(task.owner)) {
                StorageStageResult.Completed -> {
                    completedNormally = true
                }

                is StorageStageResult.NeedsNetwork -> {
                    handedOffToNetwork = scheduler.handOffToNetwork(
                        task = task,
                        priorError = stageResult.priorError,
                        scopeGeneration = scopeGeneration
                    )
                }
            }
        } finally {
            memoryCache.evictIfNeeded()
            if (handedOffToNetwork) {
                networkSignal.trySend(Unit)
            } else {
                val wakeStorage = scheduler.completeTask(
                    uuid = uuid,
                    completedNormally = completedNormally,
                    scopeGeneration = scopeGeneration
                )
                if (wakeStorage) storageSignal.trySend(Unit)
            }
        }
    }

    private suspend fun processNetworkTask(
        task: SkinRequestScheduler.NetworkTask,
        scopeGeneration: Long
    ) {
        val uuid = task.owner.uuid
        var completedNormally = false
        try {
            pipeline.executeNetworkStage(owner = task.owner, priorError = task.priorError)
            completedNormally = true
        } finally {
            memoryCache.evictIfNeeded()
            val wakeStorage = scheduler.completeTask(
                uuid = uuid,
                completedNormally = completedNormally,
                scopeGeneration = scopeGeneration
            )
            if (wakeStorage) storageSignal.trySend(Unit)
        }
    }

    private fun incrementRevision() {
        _revision.update { current -> current + 1L }
    }
}
