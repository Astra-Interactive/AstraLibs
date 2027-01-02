package ru.astrainteractive.astralibs.skin.api

import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import java.util.UUID

public fun interface OnlineSkinReader {
    public fun findOnlineSkin(uuid: UUID): PlayerSkin?
}
