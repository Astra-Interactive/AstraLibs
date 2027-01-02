package ru.astrainteractive.astralibs.skin.loader

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import ru.astrainteractive.astralibs.skin.api.SkinCache
import ru.astrainteractive.astralibs.skin.model.SkinRepositoryConfig
import ru.astrainteractive.astralibs.skin.model.SkinWorkSignal
import ru.astrainteractive.astralibs.skin.model.SkinWorkTask
import ru.astrainteractive.astralibs.skin.model.StorageStageResult
import ru.astrainteractive.astralibs.skin.pipeline.SkinLookupPipeline
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.time.Clock

internal class SkinWorkDispatcher(
    private val ioDispatcher: CoroutineDispatcher,
    private val config: SkinRepositoryConfig,
    private val cache: SkinCache,
    private val queue: SkinWorkQueue,
    private val pipeline: SkinLookupPipeline,
    private val clock: Clock,
    private val revision: MutableStateFlow<Long>
) {
    private val state = AtomicReference(DispatcherState(isDisabled = false, session = null))

    val isDisabled: Boolean
        get() = state.get().isDisabled

    fun enable() {
        ensureSession(reEnable = true)
    }

    fun disable() {
        val previous = state.getAndSet(DispatcherState(isDisabled = true, session = null))
        queue.clear()
        val session = previous.session ?: return
        session.signals.close()
        session.scope.cancel()
    }

    fun signal(workSignal: SkinWorkSignal) {
        val session = ensureSession(reEnable = false) ?: return
        sendSignal(session, workSignal)
    }

    fun launchBackground(block: suspend () -> Unit): Boolean {
        val session = ensureSession(reEnable = false) ?: return false
        session.scope.launch {
            block()
        }
        return true
    }

    private fun ensureSession(reEnable: Boolean): ActiveSession? {
        while (true) {
            val current = state.get()
            if (current.isDisabled && !reEnable) return null
            val existing = current.session
            if (existing != null) return existing
            val created = ActiveSession(
                scope = CoroutineScope(SupervisorJob() + ioDispatcher),
                signals = Channel(Channel.UNLIMITED),
                pendingSignals = ConcurrentHashMap.newKeySet(),
                storagePermits = Semaphore(config.storageConcurrency.coerceAtLeast(1)),
                networkPermits = Semaphore(config.networkConcurrency.coerceAtLeast(1))
            )
            val next = DispatcherState(isDisabled = false, session = created)
            if (state.compareAndSet(current, next)) {
                created.scope.launch {
                    created.signals.receiveAsFlow().collect { workSignal ->
                        created.pendingSignals.remove(workSignal)
                        when (workSignal) {
                            SkinWorkSignal.Storage -> dispatchStorage(created)
                            SkinWorkSignal.Network -> dispatchNetwork(created)
                        }
                    }
                }
                return created
            }
            created.signals.close()
        }
    }

    private fun sendSignal(session: ActiveSession, workSignal: SkinWorkSignal) {
        if (state.get().session !== session) return
        if (!session.pendingSignals.add(workSignal)) return
        val sent = session.signals.trySend(workSignal).isSuccess
        if (!sent) {
            session.pendingSignals.remove(workSignal)
        }
    }

    private fun dispatchStorage(session: ActiveSession) {
        while (state.get().session === session && session.storagePermits.tryAcquire()) {
            val now = clock.now()
            val task = queue.pollNextStorageTask { uuid -> cache.isFresh(uuid, now) }
            if (task == null) {
                session.storagePermits.release()
                return
            }
            session.scope.launch {
                runStorageTask(session, task)
            }
        }
    }

    private fun dispatchNetwork(session: ActiveSession) {
        while (state.get().session === session && session.networkPermits.tryAcquire()) {
            val now = clock.now()
            val task = queue.pollNextNetworkTask { uuid -> cache.isFresh(uuid, now) }
            if (task == null) {
                session.networkPermits.release()
                return
            }
            session.scope.launch {
                runNetworkTask(session, task)
            }
        }
    }

    private suspend fun runStorageTask(session: ActiveSession, task: SkinWorkTask.Storage) {
        val uuid = task.owner.uuid
        val handedOffToNetwork = AtomicBoolean(false)
        val completedNormally = AtomicBoolean(false)
        try {
            when (val stageResult = pipeline.executeStorageStage(task.owner)) {
                is StorageStageResult.Completed -> {
                    if (stageResult.changed) incrementRevision()
                    completedNormally.set(true)
                }

                is StorageStageResult.NeedsNetwork -> {
                    if (stageResult.changed) incrementRevision()
                    if (state.get().session === session) {
                        val handedOff = queue.handOffToNetwork(task, stageResult.priorError)
                        handedOffToNetwork.set(handedOff)
                    }
                }
            }
        } finally {
            cache.evictIfNeeded()
            val isCurrent = state.get().session === session
            val wakeStorage = isCurrent && !handedOffToNetwork.get() &&
                queue.completeTask(uuid, completedNormally.get())
            session.storagePermits.release()
            if (isCurrent) {
                if (handedOffToNetwork.get()) {
                    sendSignal(session, SkinWorkSignal.Network)
                    sendSignal(session, SkinWorkSignal.Storage)
                } else if (wakeStorage) {
                    sendSignal(session, SkinWorkSignal.Storage)
                }
            }
        }
    }

    private suspend fun runNetworkTask(session: ActiveSession, task: SkinWorkTask.Network) {
        val uuid = task.owner.uuid
        val completedNormally = AtomicBoolean(false)
        try {
            val changed = pipeline.executeNetworkStage(task.owner, task.priorError)
            if (changed) incrementRevision()
            completedNormally.set(true)
        } finally {
            cache.evictIfNeeded()
            val isCurrent = state.get().session === session
            val wakeStorage = isCurrent && queue.completeTask(uuid, completedNormally.get())
            session.networkPermits.release()
            if (isCurrent) {
                sendSignal(session, SkinWorkSignal.Network)
                if (wakeStorage) sendSignal(session, SkinWorkSignal.Storage)
            }
        }
    }

    private fun incrementRevision() {
        revision.update { current -> current + 1L }
    }

    private class ActiveSession(
        val scope: CoroutineScope,
        val signals: Channel<SkinWorkSignal>,
        val pendingSignals: MutableSet<SkinWorkSignal>,
        val storagePermits: Semaphore,
        val networkPermits: Semaphore
    )

    private data class DispatcherState(
        val isDisabled: Boolean,
        val session: ActiveSession?
    )
}
