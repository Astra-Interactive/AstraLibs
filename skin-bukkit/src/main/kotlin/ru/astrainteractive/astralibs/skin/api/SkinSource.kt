package ru.astrainteractive.astralibs.skin.api

import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import java.util.UUID

public fun interface SkinSource {
    public suspend fun loadSkin(uuid: UUID, name: String): Result<PlayerSkin?>
}
