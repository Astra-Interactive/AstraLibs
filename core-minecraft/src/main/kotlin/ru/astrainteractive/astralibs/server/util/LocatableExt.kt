package ru.astrainteractive.astralibs.server.util

import net.minecraft.world.entity.Entity
import net.minecraft.world.level.storage.ServerLevelData
import ru.astrainteractive.astralibs.server.Locatable
import ru.astrainteractive.astralibs.server.location.KLocation
import ru.astrainteractive.klibs.mikro.core.util.tryCast

public fun Entity.findKLocation(): KLocation? {
    val levelData = level().levelData.tryCast<ServerLevelData>() ?: return null
    return KLocation(
        x = x,
        y = y,
        z = z,
        worldName = levelData.levelName
    )
}

/** Adapts this [Entity] as a [Locatable] using its current position and world name. */
public fun Entity.asLocatable(): Locatable = Locatable {
    findKLocation() ?: error("Entity $uuid is not in a server world")
}
