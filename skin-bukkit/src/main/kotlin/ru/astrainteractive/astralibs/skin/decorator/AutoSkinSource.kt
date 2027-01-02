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
    skinsRestorerSourceProvider: () -> SkinSource,
    minecraftMojangSource: SkinSource,
    isSkinsRestorerEnabled: () -> Boolean,
    errorLogInterval: Duration = 5.minutes
) : SkinSource,
    Logger by JUtiltLogger("AstraLibs-AutoSkinSource") {

    public constructor(errorLogInterval: Duration = 5.minutes) : this(
        onlineSkinReader = BukkitOnlineSkinReader(),
        skinsRestorerSourceProvider = ::SkinsRestorerSkinSource,
        minecraftMojangSource = MinecraftMojangSkinSource(),
        isSkinsRestorerEnabled = { Bukkit.getPluginManager().isPluginEnabled(SKINS_RESTORER_PLUGIN) },
        errorLogInterval = errorLogInterval
    )

    private val sources: List<SkinSource> = listOf(
        LazyPluginSkinSource(
            pluginName = SKINS_RESTORER_PLUGIN,
            isPluginEnabled = isSkinsRestorerEnabled,
            provider = skinsRestorerSourceProvider
        ),
        minecraftMojangSource
    )

    private val loggedErrorTypes = Cache.Builder<KClass<out Throwable>, Unit>()
        .expireAfterWrite(errorLogInterval)
        .build()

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
        val onlineSkin = onlineResult.getOrNull()
        if (onlineSkin != null) return Result.success(onlineSkin)
        onlineResult.exceptionOrNull()?.let { throwable ->
            lastError = throwable
            logRateLimited(throwable, owner)
        }

        sources.forEach { source ->
            val result = source.loadSkin(owner)
            if (result.isFailure) {
                val throwable = result.exceptionOrNull() ?: return@forEach
                lastError = throwable
                logRateLimited(throwable, owner)
                return@forEach
            }
            val skin = result.getOrNull() ?: return@forEach
            return Result.success(skin)
        }

        return lastError?.let(Result.Companion::failure) ?: Result.success(null)
    }

    private companion object {
        const val SKINS_RESTORER_PLUGIN: String = "SkinsRestorer"
    }
}
