package ru.astrainteractive.astralibs.skin.api

public fun interface PluginStatusProvider {
    public fun isPluginEnabled(pluginName: String): Boolean
}
