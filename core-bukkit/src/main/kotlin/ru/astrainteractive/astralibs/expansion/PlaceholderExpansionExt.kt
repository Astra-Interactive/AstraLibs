package ru.astrainteractive.astralibs.expansion

import org.bukkit.plugin.PluginManager
import ru.astrainteractive.astralibs.lifecycle.Lifecycle

/**
 * Adapts this [PlaceholderExpansionFacade] into a [Lifecycle] that registers on enable/reload only while
 * [isPlaceholderApiEnabled] returns `true` and unregisters on disable or when PlaceholderAPI becomes unavailable.
 */
public fun PlaceholderExpansionFacade.asLifecycle(
    isPlaceholderApiEnabled: () -> Boolean
): Lifecycle = Lifecycle.Lambda(
    onEnable = {
        if (isPlaceholderApiEnabled()) register()
    },
    onReload = {
        if (!isPlaceholderApiEnabled()) {
            if (isRegistered()) unregister()
        } else {
            if (isRegistered()) unregister()
            register()
        }
    },
    onDisable = {
        if (isRegistered()) unregister()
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
