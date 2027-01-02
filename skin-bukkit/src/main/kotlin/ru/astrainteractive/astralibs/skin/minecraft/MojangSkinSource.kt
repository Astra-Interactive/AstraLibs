@file:Suppress("PackageDependencyCycle")

package ru.astrainteractive.astralibs.skin.minecraft

import com.destroystokyo.paper.profile.PlayerProfile
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import org.bukkit.Bukkit
import ru.astrainteractive.astralibs.skin.api.SkinSource
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.astralibs.skin.model.SkinApiDisabledError
import ru.astrainteractive.astralibs.skin.model.SkinApiIncompatibleError
import ru.astrainteractive.astralibs.skin.model.SkinNotFoundError
import ru.astrainteractive.astralibs.skin.model.SkinOwner
import ru.astrainteractive.astralibs.skin.model.SkinUnknownError
import ru.astrainteractive.astralibs.skin.util.isMojangAccount
import ru.astrainteractive.klibs.mikro.core.coroutines.propagateCancellationException
import java.util.UUID

internal class MojangSkinSource(
    private val ioDispatcher: CoroutineDispatcher
) : SkinSource {
    private fun findOnlineProfile(uuid: UUID): PlayerProfile? {
        return Bukkit.getPlayer(uuid)?.playerProfile?.takeIf(PlayerProfile::hasTextures)
    }

    private fun fetchMojangProfile(uuid: UUID): PlayerProfile? {
        if (!uuid.isMojangAccount()) return null
        val profile = Bukkit.createProfile(uuid)
        profile.complete(true, true)
        return profile
    }

    override suspend fun loadSkin(owner: SkinOwner): Result<PlayerSkin> {
        return withContext(ioDispatcher) {
            runCatching {
                val profile = findOnlineProfile(owner.uuid) ?: fetchMojangProfile(owner.uuid)
                profile?.properties
                    ?.firstOrNull { property -> property.name == TEXTURES_PROPERTY }
                    ?.let { property ->
                        val signature = property.signature?.takeIf(String::isNotBlank)
                        if (signature != null) {
                            PlayerSkin.Signed(value = property.value, signature = signature)
                        } else {
                            PlayerSkin.Unsigned(value = property.value)
                        }
                    }
            }
                .propagateCancellationException()
                .fold(
                    onSuccess = { skin ->
                        if (skin != null) {
                            Result.success(skin)
                        } else {
                            Result.failure(SkinNotFoundError("Mojang returned no skin for ${owner.name}"))
                        }
                    },
                    onFailure = { t ->
                        val error = when (t) {
                            is LinkageError -> SkinApiIncompatibleError(t)
                            is IllegalStateException -> SkinApiDisabledError(t)
                            else -> SkinUnknownError(t)
                        }
                        Result.failure(error)
                    }
                )
        }
    }

    private companion object {
        const val TEXTURES_PROPERTY: String = "textures"
    }
}
