package ru.astrainteractive.astralibs.skin.repository

import io.github.reactivecircus.cache4k.Cache
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.reflect.KClass
import kotlin.time.Duration
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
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
import ru.astrainteractive.astralibs.skin.model.CachedSkin
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.astralibs.skin.model.SkinOwner
import ru.astrainteractive.astralibs.skin.model.SkinRepositoryConfig
import ru.astrainteractive.klibs.mikro.core.coroutines.propagateCancellationException
import ru.astrainteractive.klibs.mikro.core.logging.JUtiltLogger
import ru.astrainteractive.klibs.mikro.core.logging.Logger

public class DefaultSkinRepository(
    private val fastSource: SkinSource,
    private val networkSource: SkinSource,
    private val onlineSkinReader: OnlineSkinReader,
    private val diskStore: SkinDiskStore?,
    private val ioDispatcher: CoroutineDispatcher,
    private val syncLifecycle: Lifecycle = Lifecycle.Empty,
    private val config: SkinRepositoryConfig = SkinRepositoryConfig(),
    private val clockMillis: () -> Long = System::currentTimeMillis
) : SkinRepository,
    Logger by JUtiltLogger("AstraLibs-SkinRepository") {

    private class MemoryEntry(
        val skin: PlayerSkin?,
        val updatedAtMillis: Long,
        val expiresAtMillis: Long,
        @Volatile var lastAccessedAtMillis: Long
    )

    private data class CacheKeyAge(
        val uuid: UUID,
        val lastAccessedAtMillis: Long,
        val updatedAtMillis: Long
    )

    private data class ActiveRequest(
        val requestKey: Any,
        val generation: Long,
        val owners: LinkedHashMap<UUID, SkinOwner>
    )

    private data class StorageTask(
        val owner: SkinOwner,
        val requestKey: Any?,
        val generation: Long
    )

    private data class NetworkTask(
        val owner: SkinOwner,
        val requestKey: Any?,
        val generation: Long,
        val priorError: Throwable?
    )

    private data class WorkerScope(
        val scope: CoroutineScope,
        val generation: Long
    )

    private data class StartResult(
        val scopeToStart: WorkerScope?,
        val activeScope: CoroutineScope?
    )

    private data class RequestScheduleResult(
        val scopeToStart: WorkerScope?,
        val shouldSignalStorage: Boolean,
        val shouldSignalNetwork: Boolean
    )

    private val memoryCache = ConcurrentHashMap<UUID, MemoryEntry>()
    private val evictionLock = Any()
    private val stateLock = Any()
    private val generationCounter = AtomicLong(0L)
    private val activeRequests = HashMap<Any, ActiveRequest>()
    private val warmUpQueue = ArrayDeque<SkinOwner>()
    private val warmUpUuids = HashSet<UUID>()
    private val networkPending = LinkedHashMap<UUID, NetworkTask>()
    private val inFlight = HashSet<UUID>()
    private val storageSignal = Channel<Unit>(Channel.CONFLATED)
    private val networkSignal = Channel<Unit>(Channel.CONFLATED)
    private val errorLogCache = Cache.Builder<KClass<out Throwable>, Unit>()
        .expireAfterWrite(config.errorLogInterval)
        .build()

    private val _revision = MutableStateFlow(0L)
    override val revision: StateFlow<Long> = _revision.asStateFlow()

    private var repositoryScope: CoroutineScope? = null
    private var currentScopeGeneration: Long = 0L
    private var isDisabled: Boolean = false

    override val lifecycle: Lifecycle = Lifecycle.Lambda(
        onEnable = { enable() },
        onDisable = { disable() }
    )

    override fun findCached(uuid: UUID): PlayerSkin? {
        val now = clockMillis()
        val entry = memoryCache[uuid]
        if (entry != null && entry.skin != null && now < entry.expiresAtMillis) {
            entry.lastAccessedAtMillis = now
            return entry.skin
        }
        val onlineSkin = readOnlineSkinSafely(uuid)
        if (onlineSkin != null) return onlineSkin
        if (entry != null && entry.skin != null) {
            entry.lastAccessedAtMillis = now
            return entry.skin
        }
        return null
    }

    override fun request(requestKey: Any, owners: Collection<SkinOwner>) {
        val now = clockMillis()
        val pendingOwners = LinkedHashMap<UUID, SkinOwner>()
        for (owner in owners) {
            if (isFreshInMemory(owner.uuid, now)) continue
            val onlineSkin = readOnlineSkinSafely(owner.uuid)
            if (onlineSkin != null) {
                recordFreshSkin(uuid = owner.uuid, skin = onlineSkin, now = now, persistAsync = true)
                continue
            }
            pendingOwners.putIfAbsent(owner.uuid, owner)
        }

        val scheduleResult = synchronized(stateLock) {
            if (isDisabled) return
            if (pendingOwners.isEmpty()) {
                activeRequests.remove(requestKey)
                pruneOrphanedNetworkTasksLocked()
                return
            }
            val scopeToStart = ensureScopeLocked()
            val generation = generationCounter.incrementAndGet()
            activeRequests[requestKey] = ActiveRequest(
                requestKey = requestKey,
                generation = generation,
                owners = pendingOwners
            )
            pruneOrphanedNetworkTasksLocked()
            var promotedNetwork = false
            for ((uuid, owner) in pendingOwners) {
                val existingNetwork = networkPending[uuid]
                val shouldPromote = existingNetwork != null &&
                    (existingNetwork.requestKey == null || existingNetwork.generation < generation)
                if (shouldPromote) {
                    networkPending[uuid] = existingNetwork.copy(
                        owner = owner,
                        requestKey = requestKey,
                        generation = generation
                    )
                    promotedNetwork = true
                }
            }
            RequestScheduleResult(
                scopeToStart = scopeToStart,
                shouldSignalStorage = true,
                shouldSignalNetwork = promotedNetwork
            )
        }

        scheduleResult.scopeToStart?.let(::launchWorkers)
        if (scheduleResult.shouldSignalStorage) {
            storageSignal.trySend(Unit)
        }
        if (scheduleResult.shouldSignalNetwork) {
            networkSignal.trySend(Unit)
        }
    }

    override fun cancelRequest(requestKey: Any) {
        synchronized(stateLock) {
            activeRequests.remove(requestKey)
            pruneOrphanedNetworkTasksLocked()
        }
    }

    override fun warmUp(owners: Collection<SkinOwner>) {
        if (owners.isEmpty()) return
        val now = clockMillis()
        val toQueue = ArrayList<SkinOwner>(owners.size)
        for (owner in owners) {
            if (isFreshInMemory(owner.uuid, now)) continue
            val onlineSkin = readOnlineSkinSafely(owner.uuid)
            if (onlineSkin != null) {
                recordFreshSkin(uuid = owner.uuid, skin = onlineSkin, now = now, persistAsync = true)
                continue
            }
            toQueue.add(owner)
        }
        if (toQueue.isEmpty()) return

        var scopeToStart: WorkerScope? = null
        val hasAdded = synchronized(stateLock) {
            if (isDisabled) return
            scopeToStart = ensureScopeLocked()
            var added = false
            for (owner in toQueue) {
                if (owner.uuid in inFlight) continue
                if (warmUpUuids.add(owner.uuid)) {
                    warmUpQueue.addLast(owner)
                    added = true
                }
            }
            added
        }

        scopeToStart?.let(::launchWorkers)
        if (hasAdded) {
            storageSignal.trySend(Unit)
        }
    }

    override fun put(uuid: UUID, skin: PlayerSkin) {
        val now = clockMillis()
        recordFreshSkin(uuid = uuid, skin = skin, now = now, persistAsync = true)
    }

    private fun enable() {
        val startResult = synchronized(stateLock) {
            isDisabled = false
            val scopeToStart = ensureScopeLocked()
            StartResult(scopeToStart = scopeToStart, activeScope = repositoryScope)
        }
        startResult.scopeToStart?.let(::launchWorkers)
        syncLifecycle.onEnable()
        val store = diskStore
        val activeScope = startResult.activeScope
        if (store != null && activeScope != null) {
            activeScope.launch {
                preloadFromDisk(store)
            }
        }
    }

    private fun disable() {
        syncLifecycle.onDisable()
        val scopeToCancel = synchronized(stateLock) {
            isDisabled = true
            currentScopeGeneration += 1L
            val current = repositoryScope
            repositoryScope = null
            activeRequests.clear()
            warmUpQueue.clear()
            warmUpUuids.clear()
            networkPending.clear()
            inFlight.clear()
            current
        }
        scopeToCancel?.cancel()
        storageSignal.tryReceive()
        networkSignal.tryReceive()
    }

    private fun ensureScopeLocked(): WorkerScope? {
        if (repositoryScope != null || isDisabled) return null
        val created = CoroutineScope(SupervisorJob() + ioDispatcher)
        val generation = currentScopeGeneration + 1L
        currentScopeGeneration = generation
        repositoryScope = created
        return WorkerScope(scope = created, generation = generation)
    }

    private fun isCurrentScope(scopeGeneration: Long): Boolean {
        return synchronized(stateLock) {
            !isDisabled && scopeGeneration == currentScopeGeneration
        }
    }

    private fun launchWorkers(workerScope: WorkerScope) {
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

    private suspend fun preloadFromDisk(store: SkinDiskStore) {
        val loaded = runCatching { store.loadAll() }
            .propagateCancellationException()
            .onFailure { throwable -> logRateLimited(throwable, "loadAll") }
            .getOrNull()
            .orEmpty()
        val maxMemoryEntries = config.maxMemoryEntries
        val entriesToInsert = when {
            maxMemoryEntries <= 0 -> emptyList()
            loaded.size > maxMemoryEntries -> {
                loaded.entries
                    .sortedByDescending { entry -> entry.value.updatedAtEpochMillis }
                    .take(maxMemoryEntries)
            }

            else -> loaded.entries.toList()
        }
        val now = clockMillis()
        var anySkinChanged = false
        for (entry in entriesToInsert) {
            if (putFromDiskIfFresher(uuid = entry.key, cached = entry.value, now = now)) {
                anySkinChanged = true
            }
        }
        if (anySkinChanged) {
            incrementRevision()
        }
        runCatching { store.prune(config.maxDiskEntries) }
            .propagateCancellationException()
            .onFailure { throwable -> logRateLimited(throwable, "prune") }
    }

    private suspend fun storageWorkerLoop(scopeGeneration: Long) {
        while (currentCoroutineContext().isActive && isCurrentScope(scopeGeneration)) {
            val task = pollNextStorageTask(scopeGeneration)
            if (task == null) {
                if (!isCurrentScope(scopeGeneration)) return
                storageSignal.receive()
                continue
            }
            processStorageTask(task = task, scopeGeneration = scopeGeneration)
        }
    }

    private suspend fun networkWorkerLoop(scopeGeneration: Long) {
        while (currentCoroutineContext().isActive && isCurrentScope(scopeGeneration)) {
            val task = pollNextNetworkTask(scopeGeneration)
            if (task == null) {
                if (!isCurrentScope(scopeGeneration)) return
                networkSignal.receive()
                continue
            }
            processNetworkTask(task = task, scopeGeneration = scopeGeneration)
        }
    }

    private fun pollNextStorageTask(scopeGeneration: Long): StorageTask? {
        val now = clockMillis()
        var selectedTask: StorageTask? = null
        var hasMoreWork = false
        synchronized(stateLock) {
            if (isDisabled || scopeGeneration != currentScopeGeneration) return null
            val sortedRequests = activeRequests.values.sortedByDescending(ActiveRequest::generation)
            for (activeRequest in sortedRequests) {
                val iterator = activeRequest.owners.values.iterator()
                while (iterator.hasNext()) {
                    val owner = iterator.next()
                    if (isFreshInMemory(owner.uuid, now)) {
                        iterator.remove()
                        continue
                    }
                    if (owner.uuid in inFlight) continue
                    inFlight.add(owner.uuid)
                    selectedTask = StorageTask(
                        owner = owner,
                        requestKey = activeRequest.requestKey,
                        generation = activeRequest.generation
                    )
                    break
                }
                if (activeRequest.owners.isEmpty()) {
                    activeRequests.remove(activeRequest.requestKey)
                }
                if (selectedTask != null) break
            }

            if (selectedTask == null) {
                while (warmUpQueue.isNotEmpty()) {
                    val owner = warmUpQueue.removeFirst()
                    warmUpUuids.remove(owner.uuid)
                    if (isFreshInMemory(owner.uuid, now)) continue
                    if (owner.uuid in inFlight) continue
                    inFlight.add(owner.uuid)
                    selectedTask = StorageTask(
                        owner = owner,
                        requestKey = null,
                        generation = 0L
                    )
                    break
                }
            }

            if (selectedTask != null) {
                hasMoreWork = hasEligibleStorageWorkLocked(now)
            }
        }
        if (hasMoreWork) {
            storageSignal.trySend(Unit)
        }
        return selectedTask
    }

    private fun pollNextNetworkTask(scopeGeneration: Long): NetworkTask? {
        val now = clockMillis()
        var selectedTask: NetworkTask? = null
        var hasMoreWork = false
        synchronized(stateLock) {
            if (isDisabled || scopeGeneration != currentScopeGeneration) return null
            while (networkPending.isNotEmpty()) {
                val candidate = selectHighestPriorityNetworkTaskLocked() ?: break
                networkPending.remove(candidate.owner.uuid)

                if (candidate.requestKey != null && !isRequestedByActiveRequestLocked(candidate.owner.uuid)) {
                    inFlight.remove(candidate.owner.uuid)
                    continue
                }

                if (isFreshInMemory(candidate.owner.uuid, now)) {
                    inFlight.remove(candidate.owner.uuid)
                    removeOwnerFromActiveRequestsLocked(candidate.owner.uuid)
                    continue
                }

                selectedTask = candidate
                break
            }
            if (selectedTask != null) {
                hasMoreWork = networkPending.isNotEmpty()
            }
        }
        if (hasMoreWork) {
            networkSignal.trySend(Unit)
        }
        return selectedTask
    }

    private suspend fun processStorageTask(task: StorageTask, scopeGeneration: Long) {
        val uuid = task.owner.uuid
        var handedOffToNetwork = false
        var completedNormally = false
        try {
            val now = clockMillis()
            if (isFreshInMemory(uuid, now)) {
                completedNormally = true
                return
            }

            val onlineSkin = readOnlineSkinSafely(uuid)
            if (onlineSkin != null) {
                recordFreshSkin(uuid = uuid, skin = onlineSkin, now = now, persistAsync = false)
                saveToDisk(uuid, CachedSkin(skin = onlineSkin, updatedAtEpochMillis = now))
                completedNormally = true
                return
            }

            val store = diskStore
            if (store != null) {
                val cached = runCatching { store.find(uuid) }
                    .propagateCancellationException()
                    .onFailure { throwable -> logRateLimited(throwable, "diskFind") }
                    .getOrNull()
                if (cached != null) {
                    val diskNow = clockMillis()
                    val isDiskFresh = diskNow - cached.updatedAtEpochMillis < config.freshTtl.inWholeMilliseconds
                    if (isDiskFresh) {
                        if (putFromDiskIfFresher(uuid = uuid, cached = cached, now = diskNow)) {
                            incrementRevision()
                        }
                        completedNormally = true
                        return
                    } else if (seedStaleDiskEntry(uuid = uuid, cached = cached, now = diskNow)) {
                        incrementRevision()
                    }
                }
            }

            val fastResult = invokeSourceSafely(fastSource, task.owner)
            var fastError: Throwable? = null
            if (fastResult.isSuccess) {
                val fastSkin = fastResult.getOrNull()
                if (fastSkin != null) {
                    val fetchedNow = clockMillis()
                    recordFreshSkin(uuid = uuid, skin = fastSkin, now = fetchedNow, persistAsync = false)
                    saveToDisk(uuid, CachedSkin(skin = fastSkin, updatedAtEpochMillis = fetchedNow))
                    completedNormally = true
                    return
                }
            } else {
                fastError = fastResult.exceptionOrNull()
                if (fastError != null) {
                    logRateLimited(fastError, "fastSource")
                }
            }

            handedOffToNetwork = handOffToNetwork(
                task = task,
                priorError = fastError,
                scopeGeneration = scopeGeneration
            )
        } finally {
            if (handedOffToNetwork) {
                networkSignal.trySend(Unit)
            } else {
                val wakeStorage = synchronized(stateLock) {
                    if (scopeGeneration != currentScopeGeneration) return@synchronized false
                    inFlight.remove(uuid)
                    if (completedNormally) {
                        removeOwnerFromActiveRequestsLocked(uuid)
                    }
                    !isDisabled && hasEligibleStorageWorkLocked(clockMillis())
                }
                if (wakeStorage) {
                    storageSignal.trySend(Unit)
                }
            }
        }
    }

    private fun handOffToNetwork(
        task: StorageTask,
        priorError: Throwable?,
        scopeGeneration: Long
    ): Boolean {
        val uuid = task.owner.uuid
        return synchronized(stateLock) {
            if (isDisabled || scopeGeneration != currentScopeGeneration) return@synchronized false
            val bestActive = findHighestGenerationActiveRequestLocked(uuid)
            when {
                bestActive != null -> {
                    networkPending[uuid] = NetworkTask(
                        owner = bestActive.owners[uuid] ?: task.owner,
                        requestKey = bestActive.requestKey,
                        generation = bestActive.generation,
                        priorError = priorError
                    )
                    true
                }

                task.requestKey == null -> {
                    networkPending[uuid] = NetworkTask(
                        owner = task.owner,
                        requestKey = null,
                        generation = 0L,
                        priorError = priorError
                    )
                    true
                }

                else -> false
            }
        }
    }

    private suspend fun processNetworkTask(task: NetworkTask, scopeGeneration: Long) {
        val uuid = task.owner.uuid
        var completedNormally = false
        try {
            val now = clockMillis()
            if (isFreshInMemory(uuid, now)) {
                completedNormally = true
                return
            }

            val onlineSkin = readOnlineSkinSafely(uuid)
            if (onlineSkin != null) {
                recordFreshSkin(uuid = uuid, skin = onlineSkin, now = now, persistAsync = false)
                saveToDisk(uuid, CachedSkin(skin = onlineSkin, updatedAtEpochMillis = now))
                completedNormally = true
                return
            }

            val result = invokeSourceSafely(networkSource, task.owner)
            val completedAt = clockMillis()
            if (result.isSuccess) {
                val skin = result.getOrNull()
                if (skin != null) {
                    recordFreshSkin(uuid = uuid, skin = skin, now = completedAt, persistAsync = false)
                    saveToDisk(uuid, CachedSkin(skin = skin, updatedAtEpochMillis = completedAt))
                } else if (task.priorError != null) {
                    recordNegativeLookup(uuid = uuid, now = completedAt, ttl = config.errorTtl)
                } else {
                    recordNegativeLookup(uuid = uuid, now = completedAt, ttl = config.missTtl)
                }
            } else {
                val throwable = result.exceptionOrNull()
                if (throwable != null) {
                    logRateLimited(throwable, "networkSource")
                }
                recordNegativeLookup(uuid = uuid, now = completedAt, ttl = config.errorTtl)
            }
            completedNormally = true
        } finally {
            val wakeStorage = synchronized(stateLock) {
                if (scopeGeneration != currentScopeGeneration) return@synchronized false
                inFlight.remove(uuid)
                if (completedNormally) {
                    removeOwnerFromActiveRequestsLocked(uuid)
                }
                !isDisabled && hasEligibleStorageWorkLocked(clockMillis())
            }
            if (wakeStorage) {
                storageSignal.trySend(Unit)
            }
        }
    }

    private suspend fun invokeSourceSafely(source: SkinSource, owner: SkinOwner): Result<PlayerSkin?> {
        return runCatching { source.loadSkin(owner) }
            .propagateCancellationException()
            .fold(
                onSuccess = { innerResult -> innerResult },
                onFailure = { throwable -> Result.failure(throwable) }
            )
    }

    private suspend fun saveToDisk(uuid: UUID, entry: CachedSkin) {
        val store = diskStore ?: return
        runCatching { store.save(uuid, entry) }
            .propagateCancellationException()
            .onFailure { throwable -> logRateLimited(throwable, "diskSave") }
    }

    private fun recordFreshSkin(uuid: UUID, skin: PlayerSkin, now: Long, persistAsync: Boolean) {
        val changed = putInMemory(uuid = uuid, skin = skin, now = now)
        if (changed) {
            incrementRevision()
        }
        if (persistAsync && diskStore != null) {
            val startResult = synchronized(stateLock) {
                if (isDisabled) return
                val scopeToStart = ensureScopeLocked()
                StartResult(scopeToStart = scopeToStart, activeScope = repositoryScope)
            }
            startResult.scopeToStart?.let(::launchWorkers)
            val entry = CachedSkin(skin = skin, updatedAtEpochMillis = now)
            startResult.activeScope?.launch {
                saveToDisk(uuid, entry)
            }
        }
    }

    private fun putInMemory(uuid: UUID, skin: PlayerSkin, now: Long): Boolean {
        val expiresAt = now + config.freshTtl.inWholeMilliseconds
        val changed = AtomicBoolean(false)
        memoryCache.compute(uuid) { _, existing ->
            changed.set(existing?.skin != skin)
            MemoryEntry(
                skin = skin,
                updatedAtMillis = now,
                expiresAtMillis = expiresAt,
                lastAccessedAtMillis = now
            )
        }
        evictMemoryIfNeeded()
        return changed.get()
    }

    private fun putFromDiskIfFresher(uuid: UUID, cached: CachedSkin, now: Long): Boolean {
        val changed = AtomicBoolean(false)
        val expiresAt = cached.updatedAtEpochMillis + config.freshTtl.inWholeMilliseconds
        memoryCache.compute(uuid) { _, existing ->
            val keepExisting = existing != null &&
                existing.skin != null &&
                existing.updatedAtMillis >= cached.updatedAtEpochMillis
            if (keepExisting) {
                existing
            } else {
                changed.set(existing?.skin != cached.skin)
                MemoryEntry(
                    skin = cached.skin,
                    updatedAtMillis = cached.updatedAtEpochMillis,
                    expiresAtMillis = expiresAt,
                    lastAccessedAtMillis = now
                )
            }
        }
        evictMemoryIfNeeded()
        return changed.get()
    }

    private fun seedStaleDiskEntry(uuid: UUID, cached: CachedSkin, now: Long): Boolean {
        val changed = AtomicBoolean(false)
        val expiresAt = cached.updatedAtEpochMillis + config.freshTtl.inWholeMilliseconds
        memoryCache.compute(uuid) { _, existing ->
            if (existing != null && existing.skin != null) {
                existing
            } else {
                changed.set(true)
                MemoryEntry(
                    skin = cached.skin,
                    updatedAtMillis = cached.updatedAtEpochMillis,
                    expiresAtMillis = expiresAt,
                    lastAccessedAtMillis = now
                )
            }
        }
        evictMemoryIfNeeded()
        return changed.get()
    }

    private fun recordNegativeLookup(uuid: UUID, now: Long, ttl: Duration) {
        val expiresAt = now + ttl.inWholeMilliseconds
        memoryCache.compute(uuid) { _, existing ->
            if (existing != null && existing.skin != null) {
                MemoryEntry(
                    skin = existing.skin,
                    updatedAtMillis = existing.updatedAtMillis,
                    expiresAtMillis = expiresAt,
                    lastAccessedAtMillis = now
                )
            } else {
                MemoryEntry(
                    skin = null,
                    updatedAtMillis = now,
                    expiresAtMillis = expiresAt,
                    lastAccessedAtMillis = now
                )
            }
        }
        evictMemoryIfNeeded()
    }

    private fun evictMemoryIfNeeded() {
        val maxEntries = config.maxMemoryEntries
        if (maxEntries <= 0) {
            memoryCache.clear()
            return
        }
        if (memoryCache.size <= maxEntries) return
        synchronized(evictionLock) {
            val excess = memoryCache.size - maxEntries
            if (excess <= 0) return
            val ordered = memoryCache.entries
                .map { entry ->
                    CacheKeyAge(
                        uuid = entry.key,
                        lastAccessedAtMillis = entry.value.lastAccessedAtMillis,
                        updatedAtMillis = entry.value.updatedAtMillis
                    )
                }
                .sortedWith(
                    compareBy<CacheKeyAge>(CacheKeyAge::lastAccessedAtMillis)
                        .thenBy(CacheKeyAge::updatedAtMillis)
                )
            val headroomBatch = (maxEntries / 10).coerceAtLeast(1)
            val removeCount = maxOf(excess, headroomBatch).coerceAtMost(ordered.size)
            for (index in 0 until removeCount) {
                memoryCache.remove(ordered[index].uuid)
            }
        }
    }

    private fun isFreshInMemory(uuid: UUID, now: Long): Boolean {
        val entry = memoryCache[uuid] ?: return false
        return now < entry.expiresAtMillis
    }

    private fun readOnlineSkinSafely(uuid: UUID): PlayerSkin? {
        return runCatching { onlineSkinReader.findOnlineSkin(uuid) }
            .onFailure { throwable -> logRateLimited(throwable, "onlineSkinReader") }
            .getOrNull()
    }

    private fun incrementRevision() {
        _revision.update { current -> current + 1L }
    }

    private fun logRateLimited(throwable: Throwable, context: String) {
        val key = throwable::class
        if (errorLogCache.get(key) != null) return
        errorLogCache.put(key, Unit)
        error(throwable) { "#$context skin operation failed" }
    }

    private fun pruneOrphanedNetworkTasksLocked() {
        val iterator = networkPending.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            val task = entry.value
            if (task.requestKey == null) continue
            val bestActive = findHighestGenerationActiveRequestLocked(entry.key)
            if (bestActive == null) {
                iterator.remove()
                inFlight.remove(entry.key)
            } else if (bestActive.requestKey != task.requestKey || bestActive.generation != task.generation) {
                entry.setValue(
                    task.copy(
                        owner = bestActive.owners[entry.key] ?: task.owner,
                        requestKey = bestActive.requestKey,
                        generation = bestActive.generation
                    )
                )
            }
        }
    }

    private fun selectHighestPriorityNetworkTaskLocked(): NetworkTask? {
        var best: NetworkTask? = null
        for (task in networkPending.values) {
            if (best == null) {
                best = task
                continue
            }
            val candidateIsActive = task.requestKey != null
            val bestIsActive = best.requestKey != null
            when {
                candidateIsActive && !bestIsActive -> best = task
                candidateIsActive && bestIsActive && task.generation > best.generation -> best = task
            }
        }
        return best
    }

    private fun isRequestedByActiveRequestLocked(uuid: UUID): Boolean {
        return activeRequests.values.any { request -> uuid in request.owners }
    }

    private fun findHighestGenerationActiveRequestLocked(uuid: UUID): ActiveRequest? {
        var best: ActiveRequest? = null
        for (request in activeRequests.values) {
            if (uuid !in request.owners) continue
            if (best == null || request.generation > best.generation) {
                best = request
            }
        }
        return best
    }

    private fun removeOwnerFromActiveRequestsLocked(uuid: UUID) {
        val iterator = activeRequests.entries.iterator()
        while (iterator.hasNext()) {
            val activeRequest = iterator.next().value
            activeRequest.owners.remove(uuid)
            if (activeRequest.owners.isEmpty()) {
                iterator.remove()
            }
        }
    }

    private fun hasEligibleStorageWorkLocked(now: Long): Boolean {
        for (request in activeRequests.values) {
            for (owner in request.owners.values) {
                if (owner.uuid !in inFlight && !isFreshInMemory(owner.uuid, now)) {
                    return true
                }
            }
        }
        for (owner in warmUpQueue) {
            if (owner.uuid !in inFlight && !isFreshInMemory(owner.uuid, now)) {
                return true
            }
        }
        return false
    }
}
