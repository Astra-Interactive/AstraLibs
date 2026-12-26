package ru.astrainteractive.astralibs.server.util

import net.minecraft.core.SectionPos
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.level.ChunkPos
import net.minecraft.world.level.storage.ServerLevelData
import ru.astrainteractive.astralibs.server.Teleportable
import ru.astrainteractive.klibs.mikro.core.util.tryCast

/**
 * Wraps this [ServerPlayer] as a [Teleportable] that teleports the player to a [KLocation].
 */
public fun ServerPlayer.asTeleportable(): Teleportable = Teleportable { location ->
    val player = this
    val server = MinecraftUtil.serverOrNull ?: return@Teleportable
    val level = server
        .allLevels
        .firstOrNull { serverLevel ->
            serverLevel.level.levelData.tryCast<ServerLevelData>()?.levelName == location.worldName
        }
        ?: return@Teleportable
    val chunkPos = ChunkPos(
        SectionPos.blockToSectionCoord(location.x),
        SectionPos.blockToSectionCoord(location.z)
    )
    level.addTeleportTicket(chunkPos, server.playerList.simulationDistance)
    player.teleportTo(level, location)
}
