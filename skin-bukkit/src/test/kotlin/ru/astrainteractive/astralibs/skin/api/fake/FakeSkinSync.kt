package ru.astrainteractive.astralibs.skin.api.fake

import ru.astrainteractive.astralibs.lifecycle.Lifecycle
import ru.astrainteractive.astralibs.skin.api.SkinSync
import ru.astrainteractive.astralibs.skin.api.SkinUpdateConsumer
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import java.util.UUID

internal class FakeSkinSync : SkinSync {
    var bindCount: Int = 0
        private set
    var enableCount: Int = 0
        private set
    var disableCount: Int = 0
        private set
    var lastConsumer: SkinUpdateConsumer? = null
        private set

    fun emitUpdate(uuid: UUID, skin: PlayerSkin) {
        lastConsumer?.onSkinUpdated(uuid, skin)
    }

    override fun bind(consumer: SkinUpdateConsumer): Lifecycle {
        bindCount += 1
        lastConsumer = consumer
        return Lifecycle.Lambda(
            onEnable = { enableCount += 1 },
            onDisable = { disableCount += 1 }
        )
    }
}
