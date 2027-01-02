package ru.astrainteractive.astralibs.skin.minecraft

import org.bukkit.Bukkit
import ru.astrainteractive.astralibs.skin.api.PluginStatusProvider

public class BukkitPluginStatusProvider : PluginStatusProvider {
    override fun isPluginEnabled(pluginName: String): Boolean {
        return Bukkit.getPluginManager().isPluginEnabled(pluginName)
    }
}
