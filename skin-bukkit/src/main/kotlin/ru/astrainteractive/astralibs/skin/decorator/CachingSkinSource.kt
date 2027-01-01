package ru.astrainteractive.astralibs.skin.decorator

import io.github.reactivecircus.cache4k.Cache
import ru.astrainteractive.astralibs.skin.api.SkinSource
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.astralibs.skin.model.SkinOwner
import java.util.UUID
import kotlin.time.Duration

internal class CachingSkinSource(
    private val delegate: SkinSource,
    timeToLive: Duration,
    maxSize: Long
) : SkinSource {
    private val cache = Cache.Builder<UUID, Result<PlayerSkin?>>()
        .expireAfterWrite(timeToLive)
        .maximumCacheSize(maxSize)
        .build()

    override suspend fun loadSkin(owner: SkinOwner): Result<PlayerSkin?> {
        return cache.get(owner.uuid) { delegate.loadSkin(owner) }
    }
}
