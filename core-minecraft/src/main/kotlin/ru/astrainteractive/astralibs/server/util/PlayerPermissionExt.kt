package ru.astrainteractive.astralibs.server.util

import net.minecraft.world.entity.player.Player

private const val OWNER_LEVEL = 4

internal fun Player.isServerOwner(): Boolean {
    return hasPermissions(OWNER_LEVEL)
}
