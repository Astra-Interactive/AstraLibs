package ru.astrainteractive.astralibs.skin.loader

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import ru.astrainteractive.astralibs.lifecycle.Lifecycle
import ru.astrainteractive.astralibs.skin.api.SkinCache
import ru.astrainteractive.astralibs.skin.api.SkinDiskStore
import ru.astrainteractive.astralibs.skin.api.SkinRepository
import ru.astrainteractive.astralibs.skin.api.SkinSync
import ru.astrainteractive.astralibs.skin.api.SkinUpdateConsumer
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.astralibs.skin.model.SkinOwner
import ru.astrainteractive.astralibs.skin.model.SkinRepositoryConfig
import ru.astrainteractive.astralibs.skin.model.SkinWorkSignal
import ru.astrainteractive.astralibs.skin.pipeline.SkinLookupPipeline
import java.util.UUID
import kotlin.time.Clock

internal class DefaultSkinRepository(
    private val cache: SkinCache,
    private val queue: SkinWorkQueue,
    private val dispatcher: SkinWorkDispatcher,
    private val pipeline: SkinLookupPipeline,
    skinSync: SkinSync,
    private val diskStore: SkinDiskStore?,
    private val config: SkinRepositoryConfig,
    private val clock: Clock,
    private val revisionFlow: MutableStateFlow<Long>
) : SkinRepository {
    override val revision: StateFlow<Long> = revisionFlow.asStateFlow()

    private val syncLifecycle: Lifecycle = skinSync.bind(SkinUpdateConsumer(::put))

    override val lifecycle: Lifecycle = Lifecycle.Lambda(
        onEnable = {
            dispatcher.enable()
            syncLifecycle.onEnable()
            if (diskStore != null) {
                dispatcher.launchBackground { pipeline.pruneDisk() }
            }
        },
        onDisable = {
            syncLifecycle.onDisable()
            dispatcher.disable()
        }
    )

    override fun findCached(uuid: UUID): PlayerSkin? {
        val now = clock.now()
        return cache.findFresh(uuid, now)
            ?: pipeline.findOnlineSkin(uuid)
            ?: cache.findStale(uuid, now)
    }

    override fun request(requestKey: Any, owners: Collection<SkinOwner>) {
        if (dispatcher.isDisabled) return
        val now = clock.now()
        val pendingOwners = buildMap {
            owners.forEach { owner ->
                if (cache.isFresh(owner.uuid, now)) return@forEach
                putIfAbsent(owner.uuid, owner)
            }
        }
        val signals = queue.enqueueRequest(requestKey, pendingOwners)
        signals.forEach(dispatcher::signal)
    }

    override fun cancelRequest(requestKey: Any) {
        queue.cancelRequest(requestKey)
    }

    override fun warmUp(owners: Collection<SkinOwner>) {
        if (dispatcher.isDisabled || owners.isEmpty()) return
        val now = clock.now()
        val toQueue = owners.filter { owner -> !cache.isFresh(owner.uuid, now) }
        if (toQueue.isEmpty()) return
        if (queue.enqueueWarmUp(toQueue)) {
            dispatcher.signal(SkinWorkSignal.Storage)
        }
    }

    override fun put(uuid: UUID, skin: PlayerSkin) {
        val now = clock.now()
        val result = cache.putFresh(
            uuid = uuid,
            skin = skin,
            now = now,
            diskWriteThrottle = config.diskWriteThrottle
        )
        if (result.changed) {
            revisionFlow.update { current -> current + 1L }
        }
        val shouldPersist = result.shouldPersist && diskStore != null
        if (!result.needsEviction && !shouldPersist) return
        val launched = dispatcher.launchBackground {
            if (result.needsEviction) {
                cache.evictIfNeeded()
            }
            if (shouldPersist) {
                pipeline.persistToDisk(
                    uuid = uuid,
                    skin = skin,
                    updatedAt = now,
                    expectedPersistedAt = result.persistedAt
                )
            }
        }
        if (!launched && shouldPersist) {
            cache.rollbackPersistedTimestamp(uuid, result.persistedAt)
        }
    }
}
