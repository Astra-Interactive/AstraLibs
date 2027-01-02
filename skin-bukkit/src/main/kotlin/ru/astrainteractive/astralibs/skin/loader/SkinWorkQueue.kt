package ru.astrainteractive.astralibs.skin.loader

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import ru.astrainteractive.astralibs.skin.model.SkinOwner
import ru.astrainteractive.astralibs.skin.model.SkinWorkSignal
import ru.astrainteractive.astralibs.skin.model.SkinWorkTask
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong

internal class SkinWorkQueue {
    private val snapshot = MutableStateFlow(QueueSnapshot.Empty)
    private val generationCounter = AtomicLong(0L)

    fun enqueueRequest(requestKey: Any, pendingOwners: Map<UUID, SkinOwner>): Set<SkinWorkSignal> {
        if (pendingOwners.isEmpty()) {
            cancelRequest(requestKey)
            return emptySet()
        }
        val generation = generationCounter.incrementAndGet()
        val request = ActiveRequest(
            requestKey = requestKey,
            generation = generation,
            owners = pendingOwners
        )
        val updated = snapshot.updateAndGet { current ->
            val nextRequests = buildMap {
                putAll(current.state.activeRequests)
                put(requestKey, request)
            }
            val pruned = pruneOrphanedNetworkTasks(current.state.copy(activeRequests = nextRequests))
            val promotedUuids = mutableSetOf<UUID>()
            val nextNetworkPending = buildMap {
                pruned.networkPending.forEach { (uuid, existingNetwork) ->
                    val pendingOwner = pendingOwners[uuid]
                    val shouldPromote = pendingOwner != null &&
                        (existingNetwork.requestKey == null || existingNetwork.generation < generation)
                    if (shouldPromote) {
                        promotedUuids.add(uuid)
                        put(
                            uuid,
                            existingNetwork.copy(
                                owner = pendingOwner,
                                requestKey = requestKey,
                                generation = generation
                            )
                        )
                    } else {
                        put(uuid, existingNetwork)
                    }
                }
            }
            val signals = if (promotedUuids.isNotEmpty()) {
                setOf(SkinWorkSignal.Storage, SkinWorkSignal.Network)
            } else {
                setOf(SkinWorkSignal.Storage)
            }
            buildSnapshot(pruned.copy(networkPending = nextNetworkPending), signals)
        }
        return updated.emittedSignals
    }

    fun cancelRequest(requestKey: Any) {
        snapshot.update { current ->
            val nextState = pruneOrphanedNetworkTasks(
                current.state.copy(activeRequests = current.state.activeRequests - requestKey)
            )
            buildSnapshot(nextState)
        }
    }

    fun enqueueWarmUp(owners: Collection<SkinOwner>): Boolean {
        if (owners.isEmpty()) return false
        val updated = snapshot.updateAndGet { current ->
            val state = current.state
            val addedOwners = mutableListOf<SkinOwner>()
            val addedUuids = mutableSetOf<UUID>()
            owners.forEach { owner ->
                if (owner.uuid in state.inFlight) return@forEach
                if (owner.uuid in state.warmUpUuids) return@forEach
                if (!addedUuids.add(owner.uuid)) return@forEach
                addedOwners.add(owner)
            }
            val nextState = if (addedOwners.isEmpty()) {
                state
            } else {
                state.copy(
                    warmUpQueue = state.warmUpQueue + addedOwners,
                    warmUpUuids = state.warmUpUuids + addedUuids
                )
            }
            val signals = if (addedOwners.isEmpty()) emptySet() else setOf(SkinWorkSignal.Storage)
            buildSnapshot(nextState, signals)
        }
        return SkinWorkSignal.Storage in updated.emittedSignals
    }

    fun pollNextStorageTask(isFresh: (UUID) -> Boolean): SkinWorkTask.Storage? {
        val updated = snapshot.updateAndGet { current ->
            val prunedRequests = buildMap {
                current.state.activeRequests.forEach { (key, request) ->
                    val remaining = request.owners.filterKeys { uuid -> !isFresh(uuid) }
                    if (remaining.isNotEmpty()) {
                        put(key, request.copy(owners = remaining))
                    }
                }
            }
            val bestRequest = prunedRequests.values
                .filter { request -> request.owners.keys.any { uuid -> uuid !in current.state.inFlight } }
                .maxByOrNull(ActiveRequest::generation)
            val activeOwner = bestRequest?.owners?.values?.firstOrNull { owner ->
                owner.uuid !in current.state.inFlight
            }
            if (bestRequest != null && activeOwner != null) {
                val task = SkinWorkTask.Storage(
                    owner = activeOwner,
                    requestKey = bestRequest.requestKey,
                    generation = bestRequest.generation
                )
                return@updateAndGet QueueSnapshot(
                    state = current.state.copy(
                        activeRequests = prunedRequests,
                        inFlight = current.state.inFlight + activeOwner.uuid
                    ),
                    polledStorage = task,
                    polledNetwork = null,
                    emittedSignals = emptySet()
                )
            }
            pollWarmUpStorageTask(
                state = current.state,
                prunedRequests = prunedRequests,
                isFresh = isFresh
            )
        }
        return updated.polledStorage
    }

    fun pollNextNetworkTask(isFresh: (UUID) -> Boolean): SkinWorkTask.Network? {
        val updated = snapshot.updateAndGet { current ->
            val state = current.state
            if (state.networkPending.isEmpty()) return@updateAndGet buildSnapshot(state)
            val ordered = state.networkPending.values.sortedWith(
                compareByDescending<SkinWorkTask.Network> { task -> task.requestKey != null }
                    .thenByDescending(SkinWorkTask.Network::generation)
            )
            val activeUuids = state.activeRequests.values.flatMapTo(mutableSetOf()) { request ->
                request.owners.keys
            }
            val droppedUuids = mutableSetOf<UUID>()
            val freshUuids = mutableSetOf<UUID>()
            val selected = ordered.firstOrNull { candidate ->
                val uuid = candidate.owner.uuid
                if (candidate.requestKey != null && uuid !in activeUuids) {
                    droppedUuids.add(uuid)
                    return@firstOrNull false
                }
                if (isFresh(uuid)) {
                    droppedUuids.add(uuid)
                    freshUuids.add(uuid)
                    return@firstOrNull false
                }
                true
            }
            val removedFromNetwork = if (selected != null) droppedUuids + selected.owner.uuid else droppedUuids
            val nextRequests = freshUuids.fold(state.activeRequests) { requests, uuid ->
                removeOwnerFromActiveRequests(requests, uuid)
            }
            QueueSnapshot(
                state = state.copy(
                    activeRequests = nextRequests,
                    networkPending = state.networkPending - removedFromNetwork,
                    inFlight = state.inFlight - droppedUuids
                ),
                polledStorage = null,
                polledNetwork = selected,
                emittedSignals = emptySet()
            )
        }
        return updated.polledNetwork
    }

    fun handOffToNetwork(task: SkinWorkTask.Storage, priorError: Throwable?): Boolean {
        val uuid = task.owner.uuid
        val updated = snapshot.updateAndGet { current ->
            val state = current.state
            val bestActive = findHighestGenerationActiveRequest(state.activeRequests, uuid)
            val networkTask = when {
                bestActive != null -> SkinWorkTask.Network(
                    owner = bestActive.owners[uuid] ?: task.owner,
                    requestKey = bestActive.requestKey,
                    generation = bestActive.generation,
                    priorError = priorError
                )

                task.requestKey != null -> null
                else -> SkinWorkTask.Network(
                    owner = task.owner,
                    requestKey = null,
                    generation = 0L,
                    priorError = priorError
                )
            }
            if (networkTask == null) {
                buildSnapshot(state)
            } else {
                val nextNetworkPending = buildMap {
                    putAll(state.networkPending)
                    put(uuid, networkTask)
                }
                buildSnapshot(
                    state = state.copy(networkPending = nextNetworkPending),
                    signals = setOf(SkinWorkSignal.Network)
                )
            }
        }
        return SkinWorkSignal.Network in updated.emittedSignals
    }

    fun completeTask(uuid: UUID, completedNormally: Boolean): Boolean {
        val updated = snapshot.updateAndGet { current ->
            val state = current.state
            val nextRequests = if (completedNormally) {
                removeOwnerFromActiveRequests(state.activeRequests, uuid)
            } else {
                state.activeRequests
            }
            val nextState = state.copy(
                activeRequests = nextRequests,
                inFlight = state.inFlight - uuid
            )
            val hasMoreStorage = nextState.activeRequests.isNotEmpty() || nextState.warmUpQueue.isNotEmpty()
            val signals = if (hasMoreStorage) setOf(SkinWorkSignal.Storage) else emptySet()
            buildSnapshot(nextState, signals)
        }
        return SkinWorkSignal.Storage in updated.emittedSignals
    }

    fun clear() {
        snapshot.value = QueueSnapshot.Empty
    }

    private fun buildSnapshot(
        state: QueueState,
        signals: Set<SkinWorkSignal> = emptySet()
    ): QueueSnapshot {
        return QueueSnapshot(
            state = state,
            polledStorage = null,
            polledNetwork = null,
            emittedSignals = signals
        )
    }

    private fun pollWarmUpStorageTask(
        state: QueueState,
        prunedRequests: Map<Any, ActiveRequest>,
        isFresh: (UUID) -> Boolean
    ): QueueSnapshot {
        val nonFreshWarmUp = state.warmUpQueue.filter { owner -> !isFresh(owner.uuid) }
        val selectedWarmUp = nonFreshWarmUp.firstOrNull { owner -> owner.uuid !in state.inFlight }
        if (selectedWarmUp == null) {
            return buildSnapshot(
                state.copy(
                    activeRequests = prunedRequests,
                    warmUpQueue = nonFreshWarmUp,
                    warmUpUuids = nonFreshWarmUp.map(SkinOwner::uuid).toSet()
                )
            )
        }
        val remainingWarmUp = nonFreshWarmUp.filter { owner -> owner.uuid != selectedWarmUp.uuid }
        val warmUpTask = SkinWorkTask.Storage(
            owner = selectedWarmUp,
            requestKey = null,
            generation = 0L
        )
        return QueueSnapshot(
            state = state.copy(
                activeRequests = prunedRequests,
                warmUpQueue = remainingWarmUp,
                warmUpUuids = remainingWarmUp.map(SkinOwner::uuid).toSet(),
                inFlight = state.inFlight + selectedWarmUp.uuid
            ),
            polledStorage = warmUpTask,
            polledNetwork = null,
            emittedSignals = emptySet()
        )
    }

    private fun pruneOrphanedNetworkTasks(state: QueueState): QueueState {
        val orphanedUuids = mutableSetOf<UUID>()
        val nextNetworkPending = buildMap {
            state.networkPending.forEach { (uuid, task) ->
                if (task.requestKey == null) {
                    put(uuid, task)
                    return@forEach
                }
                val bestActive = findHighestGenerationActiveRequest(state.activeRequests, uuid)
                if (bestActive == null) {
                    orphanedUuids.add(uuid)
                    return@forEach
                }
                val isSameRequest = bestActive.requestKey == task.requestKey &&
                    bestActive.generation == task.generation
                val updatedTask = if (isSameRequest) {
                    task
                } else {
                    task.copy(
                        owner = bestActive.owners[uuid] ?: task.owner,
                        requestKey = bestActive.requestKey,
                        generation = bestActive.generation
                    )
                }
                put(uuid, updatedTask)
            }
        }
        val nextInFlight = if (orphanedUuids.isEmpty()) state.inFlight else state.inFlight - orphanedUuids
        return state.copy(
            networkPending = nextNetworkPending,
            inFlight = nextInFlight
        )
    }

    private fun findHighestGenerationActiveRequest(
        activeRequests: Map<Any, ActiveRequest>,
        uuid: UUID
    ): ActiveRequest? {
        return activeRequests.values
            .filter { request -> uuid in request.owners }
            .maxByOrNull(ActiveRequest::generation)
    }

    private fun removeOwnerFromActiveRequests(
        activeRequests: Map<Any, ActiveRequest>,
        uuid: UUID
    ): Map<Any, ActiveRequest> {
        return buildMap {
            activeRequests.forEach { (key, activeRequest) ->
                if (uuid !in activeRequest.owners) {
                    put(key, activeRequest)
                    return@forEach
                }
                val remainingOwners = activeRequest.owners - uuid
                if (remainingOwners.isNotEmpty()) {
                    put(key, activeRequest.copy(owners = remainingOwners))
                }
            }
        }
    }

    private data class ActiveRequest(
        val requestKey: Any,
        val generation: Long,
        val owners: Map<UUID, SkinOwner>
    )

    private data class QueueState(
        val activeRequests: Map<Any, ActiveRequest>,
        val warmUpQueue: List<SkinOwner>,
        val warmUpUuids: Set<UUID>,
        val networkPending: Map<UUID, SkinWorkTask.Network>,
        val inFlight: Set<UUID>
    ) {
        companion object {
            val Empty: QueueState = QueueState(
                activeRequests = emptyMap(),
                warmUpQueue = emptyList(),
                warmUpUuids = emptySet(),
                networkPending = emptyMap(),
                inFlight = emptySet()
            )
        }
    }

    private data class QueueSnapshot(
        val state: QueueState,
        val polledStorage: SkinWorkTask.Storage?,
        val polledNetwork: SkinWorkTask.Network?,
        val emittedSignals: Set<SkinWorkSignal>
    ) {
        companion object {
            val Empty: QueueSnapshot = QueueSnapshot(
                state = QueueState.Empty,
                polledStorage = null,
                polledNetwork = null,
                emittedSignals = emptySet()
            )
        }
    }
}
