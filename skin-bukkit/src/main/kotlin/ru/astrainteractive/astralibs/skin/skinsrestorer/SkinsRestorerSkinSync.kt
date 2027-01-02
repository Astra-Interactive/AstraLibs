package ru.astrainteractive.astralibs.skin.skinsrestorer

import org.bukkit.plugin.Plugin
import ru.astrainteractive.astralibs.lifecycle.Lifecycle
import ru.astrainteractive.astralibs.skin.api.SkinSync
import ru.astrainteractive.astralibs.skin.api.SkinUpdateConsumer

internal class SkinsRestorerSkinSync(
    private val plugin: Plugin
) : SkinSync {
    override fun bind(consumer: SkinUpdateConsumer): Lifecycle {
        return SkinsRestorerSkinLifecycle(plugin = plugin, consumer = consumer)
    }
}
