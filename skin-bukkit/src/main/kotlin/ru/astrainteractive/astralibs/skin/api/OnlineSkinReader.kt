package ru.astrainteractive.astralibs.skin.api

import java.util.UUID
import ru.astrainteractive.astralibs.skin.model.PlayerSkin

public fun interface OnlineSkinReader {
    public fun findOnlineSkin(uuid: UUID): PlayerSkin?
}
