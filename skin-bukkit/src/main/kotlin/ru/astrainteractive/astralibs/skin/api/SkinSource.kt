package ru.astrainteractive.astralibs.skin.api

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.astralibs.skin.model.SkinOwner

public fun interface SkinSource {
    public suspend fun loadSkin(owner: SkinOwner): Result<PlayerSkin?>
}

@Suppress("UtilShape")
public suspend fun SkinSource.associateBySkin(
    owners: List<SkinOwner>,
    maxConcurrentLookups: Int = 4
): Map<SkinOwner, PlayerSkin> {
    return coroutineScope {
        val lookupPermits = Semaphore(maxConcurrentLookups)
        val lookups = owners.associateWith { owner ->
            async { lookupPermits.withPermit { loadSkin(owner).getOrNull() } }
        }
        buildMap {
            lookups.forEach { (owner, lookup) ->
                val skin = lookup.await() ?: return@forEach
                put(owner, skin)
            }
        }
    }
}
