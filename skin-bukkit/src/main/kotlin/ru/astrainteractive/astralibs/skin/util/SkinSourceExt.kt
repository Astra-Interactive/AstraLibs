@file:Suppress(
    "ClockSystemOutsideDi",
    "HardcodedDispatcher",
    "KindImportDirection",
    "UtilShape",
    "VerbReturnType"
)

package ru.astrainteractive.astralibs.skin.util

import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.json.Json
import org.bukkit.plugin.java.JavaPlugin
import ru.astrainteractive.astralibs.skin.api.CachedSkinSource
import ru.astrainteractive.astralibs.skin.api.SkinSource
import ru.astrainteractive.astralibs.skin.decorator.CompositeSkinSource
import ru.astrainteractive.astralibs.skin.file.FileCachedSkinRepository
import ru.astrainteractive.astralibs.skin.file.OnDiskCachedSkinSource
import ru.astrainteractive.astralibs.skin.minecraft.MojangSkinSource
import ru.astrainteractive.astralibs.skin.skinsrestorer.SkinsRestorerSkinSource
import java.io.File
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours

public fun JavaPlugin.createSkinSource(
    skinsRestorerPluginName: String = "SkinsRestorer"
): SkinSource {
    val sources = buildList {
        if (server.pluginManager.isPluginEnabled(skinsRestorerPluginName)) {
            add(SkinsRestorerSkinSource(ioDispatcher = Dispatchers.IO))
        }
        add(MojangSkinSource(ioDispatcher = Dispatchers.IO))
    }
    return CompositeSkinSource(sources = sources)
}

public fun SkinSource.toCached(
    pluginsDirectory: File,
    json: Json = Json { ignoreUnknownKeys = true },
    sharedCacheRoot: String = "AstraLibs",
    skinCacheDirectory: String = "skin-cache",
    cacheTtl: Duration = 1.hours,
    maxConcurrentLoads: Int = 4,
): CachedSkinSource {
    if (this is CachedSkinSource) return this
    val cacheDirectory = pluginsDirectory.resolve(sharedCacheRoot).resolve(skinCacheDirectory)
    val cachedSkinRepository = FileCachedSkinRepository(
        directory = cacheDirectory,
        json = json,
        ioDispatcher = Dispatchers.IO
    )
    return OnDiskCachedSkinSource(
        delegate = this,
        cachedSkinRepository = cachedSkinRepository,
        clock = Clock.System,
        ttl = cacheTtl,
        maxConcurrentLoads = maxConcurrentLoads
    )
}
