package ru.astrainteractive.astralibs.skin.sync

import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import net.skinsrestorer.api.SkinsRestorerProvider
import net.skinsrestorer.api.event.SkinApplyEvent
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.HandlerList
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.plugin.Plugin
import ru.astrainteractive.astralibs.lifecycle.Lifecycle
import ru.astrainteractive.astralibs.skin.api.OnlineSkinReader
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.klibs.mikro.core.logging.JUtiltLogger
import ru.astrainteractive.klibs.mikro.core.logging.Logger

internal class BukkitSkinSync(
    private val plugin: Plugin,
    private val onlineSkinReader: OnlineSkinReader,
    private val onSkinUpdated: (UUID, PlayerSkin) -> Unit
) : Lifecycle,
    Logger by JUtiltLogger("AstraLibs-SkinSync") {
    private val isEnabled = AtomicBoolean(false)
    private val skinsRestorerSubscribed = AtomicBoolean(false)
    private val joinListener = JoinListener()

    override fun onEnable() {
        if (!isEnabled.compareAndSet(false, true)) return
        Bukkit.getPluginManager().registerEvents(joinListener, plugin)
        if (Bukkit.getPluginManager().isPluginEnabled("SkinsRestorer") &&
            skinsRestorerSubscribed.compareAndSet(false, true)
        ) {
            try {
                subscribeSkinsRestorer()
            } catch (e: LinkageError) {
                skinsRestorerSubscribed.set(false)
                error(e) { "#onEnable failed to subscribe to SkinsRestorer SkinApplyEvent" }
            } catch (e: IllegalStateException) {
                skinsRestorerSubscribed.set(false)
                error(e) { "#onEnable failed to subscribe to SkinsRestorer SkinApplyEvent" }
            }
        }
    }

    override fun onDisable() {
        if (!isEnabled.compareAndSet(true, false)) return
        HandlerList.unregisterAll(joinListener)
    }

    private fun subscribeSkinsRestorer() {
        SkinsRestorerProvider.get().eventBus.subscribe(
            plugin,
            SkinApplyEvent::class.java
        ) { event ->
            if (!isEnabled.get() || event.isCancelled) return@subscribe
            val player = runCatching { event.getPlayer(Player::class.java) }.getOrNull() ?: return@subscribe
            val property = event.property ?: return@subscribe
            val skin = PlayerSkin(value = property.value, signature = property.signature)
            onSkinUpdated(player.uniqueId, skin)
        }
    }

    private inner class JoinListener : Listener {
        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        fun onPlayerJoin(event: PlayerJoinEvent) {
            if (!isEnabled.get()) return
            val uuid = event.player.uniqueId
            val skin = onlineSkinReader.findOnlineSkin(uuid) ?: return
            onSkinUpdated(uuid, skin)
        }
    }
}
