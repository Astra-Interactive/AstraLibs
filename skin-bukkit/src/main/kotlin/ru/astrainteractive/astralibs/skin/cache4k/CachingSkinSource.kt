package ru.astrainteractive.astralibs.skin.cache4k

import io.github.reactivecircus.cache4k.Cache
import ru.astrainteractive.astralibs.skin.api.SkinSource
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.klibs.mikro.core.logging.JUtiltLogger
import ru.astrainteractive.klibs.mikro.core.logging.Logger
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.Result.Companion.success
import kotlin.reflect.KClass
import kotlin.time.Duration.Companion.minutes

internal class CachingSkinSource(
    private val delegate: SkinSource
) : SkinSource,
    Logger by JUtiltLogger("AstraLibs-CachingSkinSource") {
    private data class Entry(val skin: PlayerSkin?)

    private val cache = Cache.Builder<UUID, Entry>()
        .expireAfterWrite(TIME_TO_LIVE)
        .maximumCacheSize(MAX_SIZE)
        .build()

    private val loggedErrorTypes = ConcurrentHashMap.newKeySet<KClass<out Throwable>>()

    override suspend fun loadSkin(uuid: UUID, name: String): Result<PlayerSkin?> {
        val entry = cache.get(uuid) {
            val skin = delegate.loadSkin(uuid, name)
                .onFailure { t ->
                    if (!loggedErrorTypes.add(t::class)) return@onFailure
                    error(t) { "#loadSkin skin of $name was not loaded" }
                }
                .getOrNull()
            Entry(skin)
        }
        return success(entry.skin)
    }

    private companion object {
        private val TIME_TO_LIVE = 5.minutes
        private const val MAX_SIZE = 1000L
    }
}
