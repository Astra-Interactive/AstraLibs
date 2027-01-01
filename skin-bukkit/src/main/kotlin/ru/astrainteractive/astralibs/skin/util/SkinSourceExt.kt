package ru.astrainteractive.astralibs.skin.util

import io.github.reactivecircus.cache4k.Cache
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.runningFold
import ru.astrainteractive.astralibs.skin.api.SkinSource
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.astralibs.skin.model.SkinOwner
import java.util.UUID
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

private val DEFAULT_TIME_TO_LIVE = 5.minutes

private const val DEFAULT_MAX_SIZE = 1000L

public fun SkinSource.toCached(
    timeToLive: Duration = DEFAULT_TIME_TO_LIVE,
    maxSize: Long = DEFAULT_MAX_SIZE
): SkinSource {
    val cache = Cache.Builder<UUID, Result<PlayerSkin?>>()
        .expireAfterWrite(timeToLive)
        .maximumCacheSize(maxSize)
        .build()
    return SkinSource { owner -> cache.get(owner.uuid) { this@toCached.loadSkin(owner) } }
}

@OptIn(ExperimentalCoroutinesApi::class)
public fun SkinSource.loadSkins(owners: Flow<List<SkinOwner>>): Flow<Map<UUID, PlayerSkin>> {
    return owners
        .distinctUntilChanged()
        .flatMapLatest { page ->
            page
                .map { owner ->
                    flow {
                        val skin = loadSkin(owner).getOrNull() ?: return@flow
                        emit(mapOf(owner.uuid to skin))
                    }
                }
                .merge()
        }
        .runningFold(emptyMap<UUID, PlayerSkin>()) { skins, loaded -> skins + loaded }
}
