package ru.astrainteractive.astralibs.skin.sync

import ru.astrainteractive.astralibs.lifecycle.Lifecycle
import ru.astrainteractive.astralibs.skin.api.SkinSync
import ru.astrainteractive.astralibs.skin.api.SkinUpdateConsumer

internal class CompositeSkinSync(
    private val syncs: List<SkinSync>
) : SkinSync {
    override fun bind(consumer: SkinUpdateConsumer): Lifecycle {
        val lifecycles = syncs.map { sync -> sync.bind(consumer) }
        return Lifecycle.Lambda(
            onEnable = { lifecycles.forEach(Lifecycle::onEnable) },
            onDisable = { lifecycles.forEach(Lifecycle::onDisable) }
        )
    }
}
