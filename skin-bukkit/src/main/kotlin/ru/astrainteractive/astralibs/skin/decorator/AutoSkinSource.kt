package ru.astrainteractive.astralibs.skin.decorator

import io.github.reactivecircus.cache4k.Cache
import ru.astrainteractive.astralibs.skin.api.OnlineSkinReader
import ru.astrainteractive.astralibs.skin.api.PluginStatusProvider
import ru.astrainteractive.astralibs.skin.api.SkinSource
import ru.astrainteractive.astralibs.skin.minecraft.BukkitOnlineSkinReader
import ru.astrainteractive.astralibs.skin.minecraft.BukkitPluginStatusProvider
import ru.astrainteractive.astralibs.skin.minecraft.MinecraftMojangSkinSource
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.astralibs.skin.model.SkinOwner
import ru.astrainteractive.astralibs.skin.skinsrestorer.SkinsRestorerSkinSource
import ru.astrainteractive.klibs.mikro.core.coroutines.propagateCancellationException
import ru.astrainteractive.klibs.mikro.core.logging.JUtiltLogger
import ru.astrainteractive.klibs.mikro.core.logging.Logger
import kotlin.reflect.KClass
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

public class AutoSkinSource internal constructor(
    private val onlineSkinReader: OnlineSkinReader,
    pluginStatusProvider: PluginStatusProvider,
    skinsRestorerSource: Lazy<SkinSource>,
    minecraftMojangSource: SkinSource,
    errorLogInterval: Duration = 5.minutes
) : SkinSource,
    Logger by JUtiltLogger("AstraLibs-AutoSkinSource") {
    private val sources: List<SkinSource> = listOf(
        LazyPluginSkinSource(
            pluginName = SKINS_RESTORER_PLUGIN,
            pluginStatusProvider = pluginStatusProvider,
            delegate = skinsRestorerSource
        ),
        minecraftMojangSource
    )

    private val loggedErrorTypes = Cache.Builder<KClass<out Throwable>, Unit>()
        .expireAfterWrite(errorLogInterval)
        .build()

    public constructor(errorLogInterval: Duration = 5.minutes) : this(
        onlineSkinReader = BukkitOnlineSkinReader(),
        pluginStatusProvider = BukkitPluginStatusProvider(),
        skinsRestorerSource = lazy(::SkinsRestorerSkinSource),
        minecraftMojangSource = MinecraftMojangSkinSource(),
        errorLogInterval = errorLogInterval
    )

    private fun logRateLimited(t: Throwable, owner: SkinOwner) {
        val key = t::class
        if (loggedErrorTypes.get(key) != null) return
        loggedErrorTypes.put(key, Unit)
        error(t) { "#loadSkin skin of ${owner.name} was not loaded" }
    }

    override suspend fun loadSkin(owner: SkinOwner): Result<PlayerSkin?> {
        val errors = mutableListOf<Throwable>()
        val onlineSkin = runCatching { onlineSkinReader.findOnlineSkin(owner.uuid) }
            .propagateCancellationException()
            .onFailure { t ->
                errors.add(t)
                logRateLimited(t, owner)
            }
            .getOrNull()
        if (onlineSkin != null) return Result.success(onlineSkin)

        sources.forEach { source ->
            val result = source.loadSkin(owner)
            val t = result.exceptionOrNull()
            if (t != null) {
                errors.add(t)
                logRateLimited(t, owner)
                return@forEach
            }
            val skin = result.getOrNull() ?: return@forEach
            return Result.success(skin)
        }

        return errors.lastOrNull()?.let(Result.Companion::failure) ?: Result.success(null)
    }

    private companion object {
        const val SKINS_RESTORER_PLUGIN: String = "SkinsRestorer"
    }
}
