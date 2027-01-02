package ru.astrainteractive.astralibs.skin.api.fake

import ru.astrainteractive.astralibs.skin.api.PluginStatusProvider
import java.util.concurrent.CopyOnWriteArrayList

internal class FakePluginStatusProvider(
    private var enabledPlugins: Set<String> = emptySet()
) : PluginStatusProvider {
    private val _checkedPlugins = CopyOnWriteArrayList<String>()

    val checkedPlugins: List<String>
        get() = _checkedPlugins.toList()

    fun setEnabled(pluginName: String, enabled: Boolean) {
        enabledPlugins = if (enabled) {
            enabledPlugins + pluginName
        } else {
            enabledPlugins - pluginName
        }
    }

    override fun isPluginEnabled(pluginName: String): Boolean {
        _checkedPlugins.add(pluginName)
        return pluginName in enabledPlugins
    }
}
