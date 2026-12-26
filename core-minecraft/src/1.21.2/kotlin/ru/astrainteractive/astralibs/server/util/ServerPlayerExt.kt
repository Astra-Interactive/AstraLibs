package ru.astrainteractive.astralibs.server.util

import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import ru.astrainteractive.astralibs.server.location.KLocation

internal fun ServerPlayer.teleportTo(level: ServerLevel, location: KLocation) {
    teleportTo(
        level,
        location.x,
        location.y,
        location.z,
        emptySet(),
        0f,
        0f,
        true
    )
}
