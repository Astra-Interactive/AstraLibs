package ru.astrainteractive.astralibs.skin.api

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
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

/**
 * Starts with an empty map because [combine] emits nothing until every flow has emitted once.
 */
@Suppress("UtilShape")
private fun SkinSource.ownerSkinFlow(
    owner: SkinOwner,
    lookupPermits: Semaphore
): Flow<Map<SkinOwner, PlayerSkin>> {
    return flow {
        emit(emptyMap())
        emit(lookupPermits.withPermit { associateBySkin(listOf(owner)) })
    }
}

/**
 * Loads each owner's skin separately, so a slow lookup does not hold back the skins already found.
 *
 * Every emitted map holds all skins found so far: first an empty one, then a fuller one as lookups finish.
 * Owners without a skin never appear in it. Nothing is emitted for an empty [owners].
 */
@Suppress("UtilShape")
public fun SkinSource.skinsFlow(
    owners: List<SkinOwner>,
    maxConcurrentLookups: Int = 4
): Flow<Map<SkinOwner, PlayerSkin>> {
    val lookupPermits = Semaphore(maxConcurrentLookups)
    val ownerSkinFlows = owners.map { owner -> ownerSkinFlow(owner, lookupPermits) }
    return combine(ownerSkinFlows) { ownerSkins ->
        buildMap { ownerSkins.forEach(::putAll) }
    }
}
