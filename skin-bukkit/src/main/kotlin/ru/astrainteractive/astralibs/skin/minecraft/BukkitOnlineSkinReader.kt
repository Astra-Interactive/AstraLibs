package ru.astrainteractive.astralibs.skin.minecraft

import com.destroystokyo.paper.profile.PlayerProfile
import java.util.UUID
import org.bukkit.Bukkit
import ru.astrainteractive.astralibs.skin.api.OnlineSkinReader
import ru.astrainteractive.astralibs.skin.model.PlayerSkin

public class BukkitOnlineSkinReader : OnlineSkinReader {
    override fun findOnlineSkin(uuid: UUID): PlayerSkin? {
        return Bukkit.getPlayer(uuid)
            ?.playerProfile
            ?.takeIf(PlayerProfile::hasTextures)
            ?.properties
            ?.firstOrNull { property -> property.name == TEXTURES_PROPERTY }
            ?.let { property -> PlayerSkin(value = property.value, signature = property.signature) }
    }

    private companion object {
        const val TEXTURES_PROPERTY: String = "textures"
    }
}
