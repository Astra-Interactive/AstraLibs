package ru.astrainteractive.astralibs.server.plugin

/** Queries whether an external plugin or mod is currently enabled on the server. */
public fun interface PluginStatusProvider {
    public fun isPluginEnabled(pluginName: String): Boolean
}
