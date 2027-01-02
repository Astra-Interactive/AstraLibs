package ru.astrainteractive.astralibs.skin.skinsrestorer

import net.skinsrestorer.api.SkinsRestorerProvider
import net.skinsrestorer.api.property.SkinIdentifier
import ru.astrainteractive.astralibs.skin.api.SkinSource
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.astralibs.skin.model.SkinOwner
import ru.astrainteractive.astralibs.skin.util.isMojangAccount
import ru.astrainteractive.klibs.mikro.core.coroutines.propagateCancellationException
import kotlin.jvm.optionals.getOrNull

internal class SkinsRestorerPlayerSkinSource : SkinSource {
    override suspend fun loadSkin(owner: SkinOwner): Result<PlayerSkin?> {
        if (owner.uuid.isMojangAccount() || owner.name.isBlank()) return Result.success(null)
        return runCatching {
            val api = SkinsRestorerProvider.get()
            val resolvedUuid = api.cacheStorage
                .getUUID(owner.name, true)
                .getOrNull()
                ?: return@runCatching null
            val stored = api.skinStorage
                .getSkinDataByIdentifier(SkinIdentifier.ofPlayer(resolvedUuid))
                .getOrNull()
            val property = stored ?: api.skinStorage
                .getPlayerSkin(resolvedUuid.toString(), true)
                .getOrNull()
                ?.skinProperty
            property?.let { skinProperty ->
                PlayerSkin(value = skinProperty.value, signature = skinProperty.signature)
            }
        }
            .propagateCancellationException()
            .let(::resolveSkinsRestorerResult)
    }
}
