package ru.astrainteractive.astralibs.skin.sync

import ru.astrainteractive.astralibs.lifecycle.Lifecycle
import ru.astrainteractive.astralibs.skin.api.PluginStatusProvider
import ru.astrainteractive.astralibs.skin.api.SkinSync
import ru.astrainteractive.astralibs.skin.api.SkinUpdateConsumer
import java.util.concurrent.atomic.AtomicReference

internal class LazyPluginSkinSync(
    private val pluginName: String,
    private val pluginStatusProvider: PluginStatusProvider,
    private val delegate: Lazy<SkinSync>
) : SkinSync {
    override fun bind(consumer: SkinUpdateConsumer): Lifecycle {
        val delegateLifecycle = AtomicReference<Lifecycle?>(null)
        return Lifecycle.Lambda(
            onEnable = {
                if (!pluginStatusProvider.isPluginEnabled(pluginName)) return@Lambda
                val existing = delegateLifecycle.get()
                val lifecycle = if (existing != null) {
                    existing
                } else {
                    val created = delegate.value.bind(consumer)
                    if (delegateLifecycle.compareAndSet(null, created)) {
                        created
                    } else {
                        delegateLifecycle.get() ?: created
                    }
                }
                lifecycle.onEnable()
            },
            onDisable = {
                delegateLifecycle.get()?.onDisable()
            }
        )
    }
}
