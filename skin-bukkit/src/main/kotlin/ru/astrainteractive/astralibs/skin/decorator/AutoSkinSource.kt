package ru.astrainteractive.astralibs.skin.decorator

import io.github.reactivecircus.cache4k.Cache
import kotlin.reflect.KClass
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import org.bukkit.Bukkit
import ru.astrainteractive.astralibs.skin.api.OnlineSkinReader
import ru.astrainteractive.astralibs.skin.api.SkinSource
import ru.astrainteractive.astralibs.skin.minecraft.BukkitOnlineSkinReader
import ru.astrainteractive.astralibs.skin.minecraft.MinecraftMojangSkinSource
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.astralibs.skin.model.SkinOwner
import ru.astrainteractive.astralibs.skin.skinsrestorer.SkinsRestorerSkinSource
import ru.astrainteractive.klibs.mikro.core.coroutines.propagateCancellationException
import ru.astrainteractive.klibs.mikro.core.logging.JUtiltLogger
import ru.astrainteractive.klibs.mikro.core.logging.Logger

public class AutoSkinSource internal constructor(
    private val onlineSkinReader: OnlineSkinReader,
    private val skinsRestorerSourceProvider: () -> SkinSource,
    private val minecraftMojangSource: SkinSource,
    private val isSkinsRestorerEnabled: () -> Boolean,
    errorLogInterval: Duration = 5.minutes
) : SkinSource,
    Logger by JUtiltLogger("AstraLibs-AutoSkinSource") {

    public constructor(errorLogInterval: Duration = 5.minutes) : this(
        onlineSkinReader = BukkitOnlineSkinReader(),
        skinsRestorerSourceProvider = ::SkinsRestorerSkinSource,
        minecraftMojangSource = MinecraftMojangSkinSource(),
        isSkinsRestorerEnabled = { Bukkit.getPluginManager().isPluginEnabled("SkinsRestorer") },
        errorLogInterval = errorLogInterval
    )

    private val skinsRestorerSkinSource by lazy(skinsRestorerSourceProvider)

    private val loggedErrorTypes = Cache.Builder<KClass<out Throwable>, Unit>()
        .expireAfterWrite(errorLogInterval)
        .build()

    private fun findEnabledSources(): List<SkinSource> {
        return buildList {
            if (isSkinsRestorerEnabled()) add(skinsRestorerSkinSource)
            add(minecraftMojangSource)
        }
    }

    private fun logRateLimited(throwable: Throwable, owner: SkinOwner) {
        val key = throwable::class
        if (loggedErrorTypes.get(key) != null) return
        loggedErrorTypes.put(key, Unit)
        error(throwable) { "#loadSkin skin of ${owner.name} was not loaded" }
    }

    override suspend fun loadSkin(owner: SkinOwner): Result<PlayerSkin?> {
        var lastError: Throwable? = null
        val onlineResult = runCatching { onlineSkinReader.findOnlineSkin(owner.uuid) }
            .propagateCancellationException()
        if (onlineResult.isSuccess) {
            val onlineSkin = onlineResult.getOrNull()
            if (onlineSkin != null) return Result.success(onlineSkin)
        } else {
            val throwable = onlineResult.exceptionOrNull()
            if (throwable != null) {
                lastError = throwable
                logRateLimited(throwable, owner)
            }
        }

        for (source in findEnabledSources()) {
            val result = source.loadSkin(owner)
            if (result.isSuccess) {
                val skin = result.getOrNull()
                if (skin != null) return Result.success(skin)
            } else {
                val throwable = result.exceptionOrNull()
                if (throwable != null) {
                    lastError = throwable
                    logRateLimited(throwable, owner)
                }
            }
        }

        return if (lastError != null) Result.failure(lastError) else Result.success(null)
    }
}
