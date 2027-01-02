package ru.astrainteractive.astralibs.skin.sync

import java.util.concurrent.atomic.AtomicBoolean
import org.bukkit.Bukkit
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.HandlerList
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.plugin.Plugin
import ru.astrainteractive.astralibs.lifecycle.Lifecycle
import ru.astrainteractive.astralibs.skin.api.OnlineSkinReader
import ru.astrainteractive.astralibs.skin.api.SkinUpdateConsumer

internal class PlayerJoinSkinLifecycle(
    private val plugin: Plugin,
    private val onlineSkinReader: OnlineSkinReader,
    private val consumer: SkinUpdateConsumer
) : Lifecycle,
    Listener {
    private val isEnabled = AtomicBoolean(false)

    override fun onEnable() {
        if (!isEnabled.compareAndSet(false, true)) return
        Bukkit.getPluginManager().registerEvents(this, plugin)
    }

    override fun onDisable() {
        if (!isEnabled.compareAndSet(true, false)) return
        HandlerList.unregisterAll(this)
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onPlayerJoin(event: PlayerJoinEvent) {
        if (!isEnabled.get()) return
        val uuid = event.player.uniqueId
        val skin = onlineSkinReader.findOnlineSkin(uuid) ?: return
        consumer.onSkinUpdated(uuid, skin)
    }
}
