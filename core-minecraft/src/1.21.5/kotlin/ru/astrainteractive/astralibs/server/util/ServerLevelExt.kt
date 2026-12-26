package ru.astrainteractive.astralibs.server.util

import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.TicketType
import net.minecraft.world.level.ChunkPos

internal fun ServerLevel.addTeleportTicket(chunkPos: ChunkPos, radius: Int) {
    chunkSource.addTicketWithRadius(TicketType.ENDER_PEARL, chunkPos, radius)
}
