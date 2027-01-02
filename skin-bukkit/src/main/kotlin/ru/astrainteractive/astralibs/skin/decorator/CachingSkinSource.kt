package ru.astrainteractive.astralibs.skin.decorator

import io.github.reactivecircus.cache4k.Cache
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import ru.astrainteractive.astralibs.skin.api.SkinSource
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.astralibs.skin.model.SkinOwner
import java.util.UUID
import kotlin.Result.Companion.success
import kotlin.time.Duration

internal class CachingSkinSource(
    private val delegate: SkinSource,
    private val dispatcher: CoroutineDispatcher,
    timeToLive: Duration,
    missTimeToLive: Duration,
    maxSize: Long
) : SkinSource {
    private val foundSkins = Cache.Builder<UUID, PlayerSkin>()
        .expireAfterWrite(timeToLive)
        .maximumCacheSize(maxSize)
        .build()

    private val recentLookups = Cache.Builder<UUID, Result<PlayerSkin?>>()
        .expireAfterWrite(missTimeToLive)
        .maximumCacheSize(maxSize)
        .build()

    override suspend fun loadSkin(owner: SkinOwner): Result<PlayerSkin?> {
        val foundSkin = foundSkins.get(owner.uuid)
        if (foundSkin != null) return success(foundSkin)
        return withContext(dispatcher) {
            recentLookups.get(owner.uuid) {
                delegate.loadSkin(owner).onSuccess { skin ->
                    if (skin != null) foundSkins.put(owner.uuid, skin)
                }
            }
        }
    }
}
