package ru.astrainteractive.astralibs.skin.sync

import org.bukkit.plugin.Plugin
import ru.astrainteractive.astralibs.lifecycle.Lifecycle
import ru.astrainteractive.astralibs.skin.api.OnlineSkinReader
import ru.astrainteractive.astralibs.skin.api.SkinSync
import ru.astrainteractive.astralibs.skin.api.SkinUpdateConsumer

internal class BukkitSkinSync(
    private val plugin: Plugin,
    private val onlineSkinReader: OnlineSkinReader
) : SkinSync {
    override fun bind(consumer: SkinUpdateConsumer): Lifecycle {
        return PlayerJoinSkinLifecycle(
            plugin = plugin,
            onlineSkinReader = onlineSkinReader,
            consumer = consumer
        )
    }
}
