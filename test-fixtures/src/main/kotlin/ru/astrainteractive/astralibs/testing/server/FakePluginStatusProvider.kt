package ru.astrainteractive.astralibs.testing.server

import ru.astrainteractive.astralibs.server.plugin.PluginStatusProvider

/** In-memory [PluginStatusProvider] backed by a mutable set of enabled plugin names. */
public class FakePluginStatusProvider(
    enabledPlugins: Collection<String> = emptyList()
) : PluginStatusProvider {
    private val enabledPlugins: MutableSet<String> = enabledPlugins.toMutableSet()

    /** Updates whether [pluginName] is reported as enabled. */
    public fun setEnabled(pluginName: String, isEnabled: Boolean) {
        if (isEnabled) {
            enabledPlugins.add(pluginName)
        } else {
            enabledPlugins.remove(pluginName)
        }
    }

    override fun isPluginEnabled(pluginName: String): Boolean {
        return pluginName in enabledPlugins
    }
}
