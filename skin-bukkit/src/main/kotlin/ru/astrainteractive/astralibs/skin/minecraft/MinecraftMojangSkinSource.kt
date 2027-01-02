package ru.astrainteractive.astralibs.skin.minecraft

import org.bukkit.Bukkit
import ru.astrainteractive.astralibs.skin.api.SkinSource
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.astralibs.skin.model.SkinOwner
import ru.astrainteractive.astralibs.skin.util.isMojangAccount
import ru.astrainteractive.klibs.mikro.core.coroutines.propagateCancellationException

internal class MinecraftMojangSkinSource : SkinSource {
    override suspend fun loadSkin(owner: SkinOwner): Result<PlayerSkin?> {
        if (!owner.uuid.isMojangAccount()) return Result.success(null)
        return runCatching {
            val profile = Bukkit.createProfile(owner.uuid)
            profile.complete(true, true)
            profile.properties
                .firstOrNull { property -> property.name == TEXTURES_PROPERTY }
                ?.let { property -> PlayerSkin(value = property.value, signature = property.signature) }
        }.propagateCancellationException()
    }

    private companion object {
        const val TEXTURES_PROPERTY: String = "textures"
    }
}
