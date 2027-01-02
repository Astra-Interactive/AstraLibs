package ru.astrainteractive.astralibs.skin.api

import ru.astrainteractive.astralibs.menu.core.Menu
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import java.util.UUID

public fun interface SkinSlotPatcher {
    public fun patch(menu: Menu, slotIndex: Int, uuid: UUID, skin: PlayerSkin): Boolean
}
