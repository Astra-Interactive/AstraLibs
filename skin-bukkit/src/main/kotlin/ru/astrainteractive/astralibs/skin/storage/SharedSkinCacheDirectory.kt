package ru.astrainteractive.astralibs.skin.storage

import java.io.File
import org.bukkit.plugin.Plugin

public fun resolveSharedSkinCacheDirectory(plugin: Plugin): File {
    val pluginsDirectory = plugin.dataFolder.parentFile ?: File("plugins")
    return pluginsDirectory.resolve("AstraLibs").resolve("skin-cache")
}
