package ru.astrainteractive.astralibs.skin.api

import java.util.UUID
import ru.astrainteractive.astralibs.skin.model.PlayerSkin

public fun interface SkinUpdateConsumer {
    public fun onSkinUpdated(uuid: UUID, skin: PlayerSkin)
}
