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
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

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

    private suspend fun loadAndKeep(owner: SkinOwner): Result<PlayerSkin?> {
        return delegate.loadSkin(owner)
            .onSuccess { skin -> if (skin != null) foundSkins.put(owner.uuid, skin) }
    }

    override suspend fun loadSkin(owner: SkinOwner): Result<PlayerSkin?> {
        val foundSkin = foundSkins.get(owner.uuid)
        if (foundSkin != null) return success(foundSkin)
        return withContext(dispatcher) {
            recentLookups.get(owner.uuid) { loadAndKeep(owner) }
        }
    }
}

@Suppress("UtilShape")
public fun SkinSource.toCached(
    dispatcher: CoroutineDispatcher,
    timeToLive: Duration = 5.minutes,
    missTimeToLive: Duration = 30.seconds,
    maxSize: Long = 1000L
): SkinSource {
    return CachingSkinSource(
        delegate = this,
        dispatcher = dispatcher,
        timeToLive = timeToLive,
        missTimeToLive = missTimeToLive,
        maxSize = maxSize
    )
}
