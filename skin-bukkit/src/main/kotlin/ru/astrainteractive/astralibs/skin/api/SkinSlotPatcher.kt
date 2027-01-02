package ru.astrainteractive.astralibs.skin.api

import java.util.UUID
import ru.astrainteractive.astralibs.menu.core.Menu
import ru.astrainteractive.astralibs.skin.model.PlayerSkin

public fun interface SkinSlotPatcher {
    public fun patch(menu: Menu, slotIndex: Int, uuid: UUID, skin: PlayerSkin): Boolean
}
