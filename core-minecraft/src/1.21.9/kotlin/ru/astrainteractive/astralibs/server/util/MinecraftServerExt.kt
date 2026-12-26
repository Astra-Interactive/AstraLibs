package ru.astrainteractive.astralibs.server.util

import com.mojang.authlib.GameProfile
import net.minecraft.server.MinecraftServer
import net.minecraft.server.players.NameAndId
import java.util.UUID

private fun NameAndId.toGameProfile(): GameProfile {
    return GameProfile(id, name)
}

internal fun MinecraftServer.findGameProfile(uuid: UUID): GameProfile? {
    return services().nameToIdCache().get(uuid).orElse(null)?.toGameProfile()
}

internal fun MinecraftServer.findGameProfile(name: String): GameProfile? {
    return services().nameToIdCache().get(name).orElse(null)?.toGameProfile()
}
