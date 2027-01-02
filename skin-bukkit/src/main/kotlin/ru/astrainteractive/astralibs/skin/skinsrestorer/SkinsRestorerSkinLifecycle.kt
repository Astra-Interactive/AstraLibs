package ru.astrainteractive.astralibs.skin.skinsrestorer

import net.skinsrestorer.api.SkinsRestorerProvider
import net.skinsrestorer.api.event.SkinApplyEvent
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import ru.astrainteractive.astralibs.lifecycle.Lifecycle
import ru.astrainteractive.astralibs.skin.api.SkinUpdateConsumer
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.klibs.mikro.core.logging.JUtiltLogger
import ru.astrainteractive.klibs.mikro.core.logging.Logger
import java.util.concurrent.atomic.AtomicBoolean

internal class SkinsRestorerSkinLifecycle(
    private val plugin: Plugin,
    private val consumer: SkinUpdateConsumer
) : Lifecycle,
    Logger by JUtiltLogger("AstraLibs-SkinsRestorerSync") {
    private val isEnabled = AtomicBoolean(false)
    private val isSubscribed = AtomicBoolean(false)

    override fun onEnable() {
        if (!isEnabled.compareAndSet(false, true)) return
        if (!isSubscribed.compareAndSet(false, true)) return
        try {
            SkinsRestorerProvider.get().eventBus.subscribe(
                plugin,
                SkinApplyEvent::class.java
            ) { event ->
                if (!isEnabled.get() || event.isCancelled) return@subscribe
                val player = runCatching { event.getPlayer(Player::class.java) }.getOrNull() ?: return@subscribe
                val property = event.property ?: return@subscribe
                val skin = PlayerSkin(value = property.value, signature = property.signature)
                consumer.update(player.uniqueId, skin)
            }
        } catch (t: LinkageError) {
            isSubscribed.set(false)
            isEnabled.set(false)
            error(t) { "#onEnable failed to subscribe to SkinsRestorer SkinApplyEvent" }
        } catch (t: IllegalStateException) {
            isSubscribed.set(false)
            isEnabled.set(false)
            error(t) { "#onEnable failed to subscribe to SkinsRestorer SkinApplyEvent" }
        }
    }

    override fun onDisable() {
        isEnabled.set(false)
    }
}
