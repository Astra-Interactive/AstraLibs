package ru.astrainteractive.astralibs.skin.file

import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import ru.astrainteractive.astralibs.skin.api.CachedSkinRepository
import ru.astrainteractive.astralibs.skin.api.CachedSkinSource
import ru.astrainteractive.astralibs.skin.api.SkinSource
import ru.astrainteractive.astralibs.skin.model.CachedSkin
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.astralibs.skin.model.SkinOwner
import kotlin.time.Clock
import kotlin.time.Duration

internal class OnDiskCachedSkinSource(
    private val delegate: SkinSource,
    private val cachedSkinRepository: CachedSkinRepository,
    private val clock: Clock,
    private val ttl: Duration,
    maxConcurrentLoads: Int
) : CachedSkinSource {
    private val lookupSemaphore = Semaphore(maxConcurrentLoads)

    private fun isFresh(entry: CachedSkin): Boolean = clock.now() - entry.updatedAt < ttl

    override suspend fun loadSkin(owner: SkinOwner): Result<PlayerSkin> {
        val cached = cachedSkinRepository.load(owner.uuid)
        if (cached != null && isFresh(cached)) return Result.success(cached.skin)

        val result = lookupSemaphore.withPermit { delegate.loadSkin(owner) }
        val loadedSkin = result.getOrNull()
        if (loadedSkin != null) {
            cachedSkinRepository.save(
                uuid = owner.uuid,
                entry = CachedSkin(skin = loadedSkin, updatedAt = clock.now())
            )
            return Result.success(loadedSkin)
        }

        return if (cached != null) {
            Result.success(cached.skin)
        } else {
            result
        }
    }
}
