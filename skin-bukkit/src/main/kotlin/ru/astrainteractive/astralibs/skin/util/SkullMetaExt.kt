package ru.astrainteractive.astralibs.skin.util

import com.destroystokyo.paper.profile.ProfileProperty
import org.bukkit.Bukkit
import org.bukkit.inventory.meta.SkullMeta
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import java.util.UUID

public fun SkullMeta.applySkin(uuid: UUID, skin: PlayerSkin) {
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
