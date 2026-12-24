package ru.astrainteractive.astralibs.server.util

import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.entity.Player
import ru.astrainteractive.astralibs.server.Teleportable

/** Adapts this [Player] as a [Teleportable]. */
public fun Player.asTeleportable(): Teleportable = Teleportable { location ->
    val player = this
    val world = Bukkit.getWorld(location.worldName) ?: error("${location.worldName} world is not found")
    teleport(
        Location(
            world,
            location.x,
            location.y,
            location.z,
            player.location.yaw,
            player.location.pitch,
        )
    )
}
