package ru.astrainteractive.astralibs.skin.skinsrestorer

import net.skinsrestorer.api.SkinsRestorerProvider
import net.skinsrestorer.api.property.SkinIdentifier
import ru.astrainteractive.astralibs.skin.api.SkinSource
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.astralibs.skin.model.SkinOwner
import ru.astrainteractive.astralibs.skin.util.isMojangAccount
import ru.astrainteractive.klibs.mikro.core.coroutines.propagateCancellationException
import kotlin.jvm.optionals.getOrNull

internal class SkinsRestorerStoredSkinSource : SkinSource {
    override suspend fun loadSkin(owner: SkinOwner): Result<PlayerSkin?> {
        return runCatching {
            val api = SkinsRestorerProvider.get()
            val playerProperty = api.playerStorage
                .getSkinOfPlayer(owner.uuid)
                .getOrNull()
            val mojangProperty = if (playerProperty == null && owner.uuid.isMojangAccount()) {
                api.skinStorage
                    .getSkinDataByIdentifier(SkinIdentifier.ofPlayer(owner.uuid))
                    .getOrNull()
            } else {
                null
            }
            val storedProperty = playerProperty ?: mojangProperty
            storedProperty?.let { property ->
                PlayerSkin(value = property.value, signature = property.signature)
            }
        }
            .propagateCancellationException()
            .let(::resolveSkinsRestorerResult)
    }
}
