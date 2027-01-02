package ru.astrainteractive.astralibs.server.plugin

import org.bukkit.plugin.PluginManager

/** [PluginStatusProvider] backed by Bukkit's [PluginManager]. */
public class BukkitPluginStatusProvider(
    private val pluginManager: PluginManager
) : PluginStatusProvider {
    override fun isPluginEnabled(pluginName: String): Boolean {
        return pluginManager.isPluginEnabled(pluginName)
    }
}

/** Adapts this [PluginManager] as a [PluginStatusProvider]. */
public fun PluginManager.asPluginStatusProvider(): PluginStatusProvider {
    return BukkitPluginStatusProvider(this)
}
