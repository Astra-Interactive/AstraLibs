package ru.astrainteractive.astralibs.skin.repository

import java.util.UUID
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import ru.astrainteractive.astralibs.skin.model.SkinOwner

internal class SkinRequestScheduler(
    private val ioDispatcher: CoroutineDispatcher
) {
    internal data class WorkerScope(
        val scope: CoroutineScope,
        val generation: Long
    )

    internal data class StartResult(
        val scopeToStart: WorkerScope?,
        val activeScope: CoroutineScope?
    )

    internal data class RequestScheduleResult(
        val scopeToStart: WorkerScope?,
        val shouldSignalStorage: Boolean,
        val shouldSignalNetwork: Boolean
    )

    internal data class WarmUpScheduleResult(
        val scopeToStart: WorkerScope?,
        val shouldSignalStorage: Boolean
    )

    internal data class StorageTask(
        val owner: SkinOwner,
        val requestKey: Any?,
        val generation: Long
    )

    internal data class NetworkTask(
        val owner: SkinOwner,
        val requestKey: Any?,
        val generation: Long,
        val priorError: Throwable?
    )

    internal data class StoragePollResult(
        val task: StorageTask?,
        val hasMoreWork: Boolean
    )

    internal data class NetworkPollResult(
        val task: NetworkTask?,
        val hasMoreWork: Boolean
    )

    private data class ActiveRequest(
        val requestKey: Any,
        val generation: Long,
        val owners: LinkedHashMap<UUID, SkinOwner>
    )

    private val stateLock = Any()
    private val generationCounter = AtomicLong(0L)
    private val activeRequests = HashMap<Any, ActiveRequest>()
    private val warmUpQueue = ArrayDeque<SkinOwner>()
    private val warmUpUuids = HashSet<UUID>()
    private val networkPending = LinkedHashMap<UUID, NetworkTask>()
    private val inFlight = HashSet<UUID>()

    private var repositoryScope: CoroutineScope? = null
    private var currentScopeGeneration: Long = 0L
    private var isDisabled: Boolean = false

    fun enable(): StartResult {
        return synchronized(stateLock) {
            isDisabled = false
            val scopeToStart = ensureScopeLocked()
            StartResult(scopeToStart = scopeToStart, activeScope = repositoryScope)
        }
    }

    fun disable(): CoroutineScope? {
        return synchronized(stateLock) {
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
    }

    fun ensureActiveScope(): StartResult {
        return synchronized(stateLock) {
            if (isDisabled) return@synchronized StartResult(scopeToStart = null, activeScope = null)
            val scopeToStart = ensureScopeLocked()
            StartResult(scopeToStart = scopeToStart, activeScope = repositoryScope)
        }
    }

    fun isCurrentScope(scopeGeneration: Long): Boolean {
        return synchronized(stateLock) {
            !isDisabled && scopeGeneration == currentScopeGeneration
        }
    }

    fun request(requestKey: Any, pendingOwners: LinkedHashMap<UUID, SkinOwner>): RequestScheduleResult {
        return synchronized(stateLock) {
            if (isDisabled) {
                return@synchronized RequestScheduleResult(
                    scopeToStart = null,
                    shouldSignalStorage = false,
                    shouldSignalNetwork = false
                )
            }
            if (pendingOwners.isEmpty()) {
                activeRequests.remove(requestKey)
                pruneOrphanedNetworkTasksLocked()
                return@synchronized RequestScheduleResult(
                    scopeToStart = null,
                    shouldSignalStorage = false,
                    shouldSignalNetwork = false
                )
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
            pendingOwners.forEach { (uuid, owner) ->
                val existingNetwork = networkPending[uuid] ?: return@forEach
                val shouldPromote = existingNetwork.requestKey == null || existingNetwork.generation < generation
                if (!shouldPromote) return@forEach
                networkPending[uuid] = existingNetwork.copy(
                    owner = owner,
                    requestKey = requestKey,
                    generation = generation
                )
                promotedNetwork = true
            }
            RequestScheduleResult(
                scopeToStart = scopeToStart,
                shouldSignalStorage = true,
                shouldSignalNetwork = promotedNetwork
            )
        }
    }

    fun cancelRequest(requestKey: Any) {
        synchronized(stateLock) {
            activeRequests.remove(requestKey)
            pruneOrphanedNetworkTasksLocked()
        }
    }

    fun warmUp(owners: List<SkinOwner>): WarmUpScheduleResult {
        return synchronized(stateLock) {
            if (isDisabled) return@synchronized WarmUpScheduleResult(scopeToStart = null, shouldSignalStorage = false)
            val scopeToStart = ensureScopeLocked()
            var added = false
            owners.forEach { owner ->
                if (owner.uuid in inFlight) return@forEach
                if (!warmUpUuids.add(owner.uuid)) return@forEach
                warmUpQueue.addLast(owner)
                added = true
            }
            WarmUpScheduleResult(scopeToStart = scopeToStart, shouldSignalStorage = added)
        }
    }

    fun pollNextStorageTask(scopeGeneration: Long, isFresh: (UUID) -> Boolean): StoragePollResult {
        return synchronized(stateLock) {
            if (isDisabled || scopeGeneration != currentScopeGeneration) {
                return@synchronized StoragePollResult(task = null, hasMoreWork = false)
            }
            val activeTask = pollHighestPriorityActiveRequestLocked(isFresh)
            if (activeTask != null) {
                return@synchronized StoragePollResult(
                    task = activeTask,
                    hasMoreWork = hasMoreStorageWorkLocked()
                )
            }
            val warmUpTask = pollWarmUpTaskLocked(isFresh)
            StoragePollResult(
                task = warmUpTask,
                hasMoreWork = warmUpTask != null && hasMoreStorageWorkLocked()
            )
        }
    }

    fun pollNextNetworkTask(scopeGeneration: Long, isFresh: (UUID) -> Boolean): NetworkPollResult {
        return synchronized(stateLock) {
            if (isDisabled || scopeGeneration != currentScopeGeneration) {
                return@synchronized NetworkPollResult(task = null, hasMoreWork = false)
            }
            while (networkPending.isNotEmpty()) {
                val candidate = selectHighestPriorityNetworkTaskLocked() ?: break
                networkPending.remove(candidate.owner.uuid)

                if (candidate.requestKey != null && !isRequestedByActiveRequestLocked(candidate.owner.uuid)) {
                    inFlight.remove(candidate.owner.uuid)
                    continue
                }
                if (isFresh(candidate.owner.uuid)) {
                    inFlight.remove(candidate.owner.uuid)
                    removeOwnerFromActiveRequestsLocked(candidate.owner.uuid)
                    continue
                }
                return@synchronized NetworkPollResult(
                    task = candidate,
                    hasMoreWork = networkPending.isNotEmpty()
                )
            }
            NetworkPollResult(task = null, hasMoreWork = false)
        }
    }

    fun handOffToNetwork(
        task: StorageTask,
        priorError: Throwable?,
        scopeGeneration: Long
    ): Boolean {
        val uuid = task.owner.uuid
        return synchronized(stateLock) {
            if (isDisabled || scopeGeneration != currentScopeGeneration) return@synchronized false
            val bestActive = findHighestGenerationActiveRequestLocked(uuid)
            if (bestActive != null) {
                networkPending[uuid] = NetworkTask(
                    owner = bestActive.owners[uuid] ?: task.owner,
                    requestKey = bestActive.requestKey,
                    generation = bestActive.generation,
                    priorError = priorError
                )
                return@synchronized true
            }
            if (task.requestKey != null) return@synchronized false
            networkPending[uuid] = NetworkTask(
                owner = task.owner,
                requestKey = null,
                generation = 0L,
                priorError = priorError
            )
            true
        }
    }

    fun completeTask(uuid: UUID, completedNormally: Boolean, scopeGeneration: Long): Boolean {
        return synchronized(stateLock) {
            if (scopeGeneration != currentScopeGeneration) return@synchronized false
            inFlight.remove(uuid)
            if (completedNormally) {
                removeOwnerFromActiveRequestsLocked(uuid)
            }
            !isDisabled && hasMoreStorageWorkLocked()
        }
    }

    private fun ensureScopeLocked(): WorkerScope? {
        if (repositoryScope != null || isDisabled) return null
        val created = CoroutineScope(SupervisorJob() + ioDispatcher)
        val generation = currentScopeGeneration + 1L
        currentScopeGeneration = generation
        repositoryScope = created
        return WorkerScope(scope = created, generation = generation)
    }

    private fun pollHighestPriorityActiveRequestLocked(isFresh: (UUID) -> Boolean): StorageTask? {
        var bestRequest: ActiveRequest? = null
        var bestOwner: SkinOwner? = null
        val iterator = activeRequests.entries.iterator()
        while (iterator.hasNext()) {
            val activeRequest = iterator.next().value
            pruneFreshOwnersLocked(activeRequest, isFresh)
            if (activeRequest.owners.isEmpty()) {
                iterator.remove()
                continue
            }
            if (bestRequest != null && activeRequest.generation <= bestRequest.generation) continue
            val candidateOwner = activeRequest.owners.values.firstOrNull { owner ->
                owner.uuid !in inFlight
            } ?: continue
            bestRequest = activeRequest
            bestOwner = candidateOwner
        }
        val selectedRequest = bestRequest ?: return null
        val selectedOwner = bestOwner ?: return null
        inFlight.add(selectedOwner.uuid)
        return StorageTask(
            owner = selectedOwner,
            requestKey = selectedRequest.requestKey,
            generation = selectedRequest.generation
        )
    }

    private fun pruneFreshOwnersLocked(activeRequest: ActiveRequest, isFresh: (UUID) -> Boolean) {
        val iterator = activeRequest.owners.values.iterator()
        while (iterator.hasNext()) {
            val owner = iterator.next()
            if (isFresh(owner.uuid)) {
                iterator.remove()
            }
        }
    }

    private fun pollWarmUpTaskLocked(isFresh: (UUID) -> Boolean): StorageTask? {
        while (warmUpQueue.isNotEmpty()) {
            val owner = warmUpQueue.removeFirst()
            warmUpUuids.remove(owner.uuid)
            if (isFresh(owner.uuid) || owner.uuid in inFlight) continue
            inFlight.add(owner.uuid)
            return StorageTask(owner = owner, requestKey = null, generation = 0L)
        }
        return null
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
                continue
            }
            if (bestActive.requestKey == task.requestKey && bestActive.generation == task.generation) continue
            entry.setValue(
                task.copy(
                    owner = bestActive.owners[entry.key] ?: task.owner,
                    requestKey = bestActive.requestKey,
                    generation = bestActive.generation
                )
            )
        }
    }

    private fun selectHighestPriorityNetworkTaskLocked(): NetworkTask? {
        return networkPending.values.maxWithOrNull(
            compareBy<NetworkTask> { task -> task.requestKey != null }
                .thenBy(NetworkTask::generation)
        )
    }

    private fun isRequestedByActiveRequestLocked(uuid: UUID): Boolean {
        return activeRequests.values.any { request -> uuid in request.owners }
    }

    private fun findHighestGenerationActiveRequestLocked(uuid: UUID): ActiveRequest? {
        var best: ActiveRequest? = null
        activeRequests.values.forEach { request ->
            if (uuid !in request.owners) return@forEach
            val currentBest = best
            if (currentBest == null || request.generation > currentBest.generation) {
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

    private fun hasMoreStorageWorkLocked(): Boolean {
        return activeRequests.isNotEmpty() || warmUpQueue.isNotEmpty()
    }
}
