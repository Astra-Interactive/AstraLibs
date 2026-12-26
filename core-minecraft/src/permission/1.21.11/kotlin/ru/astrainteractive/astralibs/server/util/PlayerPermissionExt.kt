package ru.astrainteractive.astralibs.server.util

import net.minecraft.server.permissions.Permissions
import net.minecraft.world.entity.player.Player

internal fun Player.isServerOwner(): Boolean {
    return permissions().hasPermission(Permissions.COMMANDS_OWNER)
}
