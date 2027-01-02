package ru.astrainteractive.astralibs.skin.sync

import org.bukkit.Bukkit
import ru.astrainteractive.astralibs.lifecycle.Lifecycle
import ru.astrainteractive.astralibs.skin.api.SkinSync
import ru.astrainteractive.astralibs.skin.api.SkinUpdateConsumer

internal class LazyPluginSkinSync(
    private val pluginName: String,
    private val isPluginEnabled: () -> Boolean = {
        Bukkit.getPluginManager().isPluginEnabled(pluginName)
    },
    private val provider: () -> SkinSync
) : SkinSync {
    override fun bind(consumer: SkinUpdateConsumer): Lifecycle {
        var delegateLifecycle: Lifecycle? = null
        return Lifecycle.Lambda(
            onEnable = {
                if (!isPluginEnabled()) return@Lambda
                val lifecycle = delegateLifecycle ?: provider().bind(consumer).also { created ->
                    delegateLifecycle = created
                }
                lifecycle.onEnable()
            },
            onDisable = {
                delegateLifecycle?.onDisable()
            }
        )
    }
}
