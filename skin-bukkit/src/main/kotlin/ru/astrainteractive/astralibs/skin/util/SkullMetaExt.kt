package ru.astrainteractive.astralibs.skin.util

import com.destroystokyo.paper.profile.PlayerProfile
import com.destroystokyo.paper.profile.ProfileProperty
import org.bukkit.Bukkit
import org.bukkit.OfflinePlayer
import org.bukkit.inventory.meta.SkullMeta
import ru.astrainteractive.astralibs.skin.model.PlayerSkin

private const val PREMIUM_UUID_VERSION = 4

public fun SkullMeta.applyHead(player: OfflinePlayer, skin: PlayerSkin?) {
    val uuid = player.uniqueId
    val onlineProfile = player.player?.playerProfile?.takeIf(PlayerProfile::hasTextures)
    when {
        skin != null -> {
            val profile = Bukkit.createProfile(uuid)
            profile.setProperty(
                ProfileProperty(
                    "textures",
                    skin.value,
                    skin.signature
                )
            )
            playerProfile = profile
        }
        onlineProfile != null -> playerProfile = onlineProfile
        uuid.version() == PREMIUM_UUID_VERSION -> owningPlayer = Bukkit.getOfflinePlayer(uuid)
    }
}
