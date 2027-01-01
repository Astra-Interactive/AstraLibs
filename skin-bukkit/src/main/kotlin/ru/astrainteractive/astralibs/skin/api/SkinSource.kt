package ru.astrainteractive.astralibs.skin.api

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.astralibs.skin.model.SkinOwner

public fun interface SkinSource {
    public suspend fun loadSkin(owner: SkinOwner): Result<PlayerSkin?>
}

@Suppress("UtilShape")
public suspend fun SkinSource.associateBySkin(owners: List<SkinOwner>): Map<SkinOwner, PlayerSkin> {
    return coroutineScope {
        val lookups = owners.associateWith { owner -> async { loadSkin(owner).getOrNull() } }
        buildMap {
            lookups.forEach { (owner, lookup) ->
                val skin = lookup.await() ?: return@forEach
                put(owner, skin)
            }
        }
    }
}
