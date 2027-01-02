package ru.astrainteractive.astralibs.skin.api.fake

import ru.astrainteractive.astralibs.skin.api.SkinSource
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.astralibs.skin.model.SkinOwner

internal class FakeSkinSource(
    private val loader: suspend (SkinOwner) -> Result<PlayerSkin>
) : SkinSource {
    val requestedOwners: MutableList<SkinOwner> = mutableListOf()

    override suspend fun loadSkin(owner: SkinOwner): Result<PlayerSkin> {
        requestedOwners += owner
        return loader(owner)
    }
}
