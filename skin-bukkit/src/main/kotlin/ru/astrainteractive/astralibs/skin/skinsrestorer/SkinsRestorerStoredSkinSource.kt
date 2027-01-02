package ru.astrainteractive.astralibs.skin.skinsrestorer

import kotlin.jvm.optionals.getOrNull
import net.skinsrestorer.api.SkinsRestorer
import net.skinsrestorer.api.SkinsRestorerProvider
import net.skinsrestorer.api.property.SkinIdentifier
import org.bukkit.Bukkit
import ru.astrainteractive.astralibs.skin.api.SkinSource
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.astralibs.skin.model.SkinOwner
import ru.astrainteractive.astralibs.skin.skinsrestorer.SkinsRestorerErrorMapper.mapError
import ru.astrainteractive.astralibs.skin.util.isMojangAccount
import ru.astrainteractive.klibs.mikro.core.coroutines.propagateCancellationException

internal class SkinsRestorerStoredSkinSource(
    private val isPluginEnabled: () -> Boolean = {
        Bukkit.getPluginManager().isPluginEnabled("SkinsRestorer")
    },
    private val apiProvider: () -> SkinsRestorer = { SkinsRestorerProvider.get() }
) : SkinSource {
    override suspend fun loadSkin(owner: SkinOwner): Result<PlayerSkin?> {
        if (!isPluginEnabled()) return Result.success(null)
        return runCatching {
            val api = apiProvider()
            val storedProperty = api.playerStorage
                .getSkinOfPlayer(owner.uuid)
                .getOrNull()
                ?: if (owner.uuid.isMojangAccount()) {
                    api.skinStorage
                        .getSkinDataByIdentifier(SkinIdentifier.ofPlayer(owner.uuid))
                        .getOrNull()
                } else {
                    null
                }
            storedProperty?.let { property ->
                PlayerSkin(value = property.value, signature = property.signature)
            }
        }
            .propagateCancellationException()
            .mapError()
    }
}
