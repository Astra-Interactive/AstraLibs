package ru.astrainteractive.astralibs.skin.skinsrestorer

import net.skinsrestorer.api.SkinsRestorerProvider
import ru.astrainteractive.astralibs.skin.api.SkinSource
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.astralibs.skin.model.SkinOwner
import ru.astrainteractive.astralibs.skin.util.isMojangAccount
import ru.astrainteractive.klibs.mikro.core.coroutines.propagateCancellationException
import kotlin.jvm.optionals.getOrNull

internal class SkinsRestorerSkinSource : SkinSource {
    override suspend fun loadSkin(owner: SkinOwner): Result<PlayerSkin?> {
        return runCatching {
            SkinsRestorerProvider.get()
                .playerStorage
                .getSkinForPlayer(
                    owner.uuid,
                    owner.name,
                    owner.uuid.isMojangAccount()
                )
                .getOrNull()
                ?.let { property -> PlayerSkin(value = property.value, signature = property.signature) }
        }
            .propagateCancellationException()
            .let(::resolveSkinsRestorerResult)
    }
}
