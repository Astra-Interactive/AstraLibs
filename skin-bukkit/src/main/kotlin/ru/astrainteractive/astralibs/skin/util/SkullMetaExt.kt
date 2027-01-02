package ru.astrainteractive.astralibs.skin.util

import com.destroystokyo.paper.profile.ProfileProperty
import org.bukkit.Bukkit
import org.bukkit.inventory.meta.SkullMeta
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import java.util.UUID

public fun SkullMeta.applySkin(uuid: UUID, skin: PlayerSkin) {
    val profile = Bukkit.createProfile(uuid)
    val signature = when (skin) {
        is PlayerSkin.Signed -> skin.signature
        is PlayerSkin.Unsigned -> null
    }
    val property = ProfileProperty(
        "textures",
        skin.value,
        signature
    )
    profile.setProperty(property)
    playerProfile = profile
}
