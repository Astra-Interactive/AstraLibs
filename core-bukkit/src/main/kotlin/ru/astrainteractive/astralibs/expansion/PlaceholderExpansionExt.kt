package ru.astrainteractive.astralibs.expansion

import org.bukkit.plugin.PluginManager
import ru.astrainteractive.astralibs.lifecycle.Lifecycle
import ru.astrainteractive.astralibs.server.plugin.PluginStatusProvider
import ru.astrainteractive.astralibs.server.plugin.asPluginStatusProvider

/**
 * Adapts this [PlaceholderExpansionFacade] into a [Lifecycle] that registers on enable/reload and unregisters on
 * disable only while [pluginStatusProvider] reports [pluginName] as enabled.
 */
public fun PlaceholderExpansionFacade.asLifecycle(
    pluginStatusProvider: PluginStatusProvider,
    pluginName: String = "PlaceholderAPI"
): Lifecycle = Lifecycle.Lambda(
    onEnable = {
        if (pluginStatusProvider.isPluginEnabled(pluginName)) register()
    },
    onReload = {
        if (pluginStatusProvider.isPluginEnabled(pluginName)) {
            if (isRegistered()) unregister()
            register()
        }
    },
    onDisable = {
        if (pluginStatusProvider.isPluginEnabled(pluginName) && isRegistered()) unregister()
    }
)

/**
 * Adapts this [PlaceholderExpansionFacade] into a [Lifecycle] guarded by [PluginManager.isPluginEnabled]
 * for [pluginName].
 */
public fun PlaceholderExpansionFacade.asLifecycle(
    pluginManager: PluginManager,
    pluginName: String = "PlaceholderAPI"
): Lifecycle = asLifecycle(pluginManager.asPluginStatusProvider(), pluginName)
