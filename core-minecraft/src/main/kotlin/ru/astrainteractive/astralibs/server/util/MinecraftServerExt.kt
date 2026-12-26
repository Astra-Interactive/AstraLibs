package ru.astrainteractive.astralibs.server.util

import com.mojang.authlib.GameProfile
import net.minecraft.server.MinecraftServer
import java.util.UUID

internal fun MinecraftServer.findGameProfile(uuid: UUID): GameProfile? {
    return profileCache?.get(uuid)?.orElse(null)
}

internal fun MinecraftServer.findGameProfile(name: String): GameProfile? {
    return profileCache?.get(name)?.orElse(null)
}
