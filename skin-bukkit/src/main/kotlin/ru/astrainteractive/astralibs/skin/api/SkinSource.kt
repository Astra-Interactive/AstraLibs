package ru.astrainteractive.astralibs.skin.api

import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.astralibs.skin.model.SkinOwner

public fun interface SkinSource {
    public suspend fun loadSkin(owner: SkinOwner): Result<PlayerSkin?>
}
