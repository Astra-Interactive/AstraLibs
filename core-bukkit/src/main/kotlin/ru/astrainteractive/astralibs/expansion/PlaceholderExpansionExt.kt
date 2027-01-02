package ru.astrainteractive.astralibs.expansion

import org.bukkit.plugin.PluginManager
import ru.astrainteractive.astralibs.lifecycle.Lifecycle

/**
 * Adapts this [PlaceholderExpansionFacade] into a [Lifecycle] that registers on enable/reload and unregisters on
 * disable only while [isPlaceholderApiEnabled] returns `true`.
 */
public fun PlaceholderExpansionFacade.asLifecycle(
    isPlaceholderApiEnabled: () -> Boolean
): Lifecycle = Lifecycle.Lambda(
    onEnable = {
        if (isPlaceholderApiEnabled()) register()
    },
    onReload = {
        if (isPlaceholderApiEnabled()) {
            if (isRegistered()) unregister()
            register()
        }
    },
    onDisable = {
        if (isPlaceholderApiEnabled() && isRegistered()) unregister()
    }
)

/**
 * Adapts this [PlaceholderExpansionFacade] into a [Lifecycle] guarded by [PluginManager.isPluginEnabled]
 * for [pluginName].
 */
public fun PlaceholderExpansionFacade.asLifecycle(
    pluginManager: PluginManager,
    pluginName: String = "PlaceholderAPI"
): Lifecycle = asLifecycle { pluginManager.isPluginEnabled(pluginName) }
