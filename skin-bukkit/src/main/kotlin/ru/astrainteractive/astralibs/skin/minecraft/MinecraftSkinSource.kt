package ru.astrainteractive.astralibs.skin.minecraft

import com.destroystokyo.paper.profile.PlayerProfile
import org.bukkit.Bukkit
import ru.astrainteractive.astralibs.skin.api.SkinSource
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.astralibs.skin.model.SkinOwner
import ru.astrainteractive.klibs.mikro.core.coroutines.propagateCancellationException
import java.util.UUID

internal class MinecraftSkinSource : SkinSource {
    private fun findOnlineProfile(uuid: UUID): PlayerProfile? {
        return Bukkit.getPlayer(uuid)?.playerProfile?.takeIf(PlayerProfile::hasTextures)
    }

    private fun fetchMojangProfile(uuid: UUID): PlayerProfile? {
        if (uuid.version() != PREMIUM_UUID_VERSION) return null
        val profile = Bukkit.createProfile(uuid)
        profile.complete(true, true)
        return profile
    }

    override suspend fun loadSkin(owner: SkinOwner): Result<PlayerSkin?> {
        return runCatching {
            val profile = findOnlineProfile(owner.uuid) ?: fetchMojangProfile(owner.uuid)
            profile?.properties
                ?.firstOrNull { property -> property.name == "textures" }
                ?.let { property -> PlayerSkin(value = property.value, signature = property.signature) }
        }.propagateCancellationException()
    }

    private companion object {
        const val PREMIUM_UUID_VERSION = 4
    }
}
