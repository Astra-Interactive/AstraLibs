package ru.astrainteractive.astralibs.server.util

import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.TicketType
import net.minecraft.world.level.ChunkPos

private const val POST_TELEPORT_TICKS = 5

private val postTeleportTicket: TicketType<ChunkPos> = TicketType.create(
    "post_teleport",
    Comparator.comparingLong(ChunkPos::toLong),
    POST_TELEPORT_TICKS
)

internal fun ServerLevel.addTeleportTicket(chunkPos: ChunkPos, radius: Int) {
    chunkSource.addRegionTicket(postTeleportTicket, chunkPos, radius, chunkPos)
}
