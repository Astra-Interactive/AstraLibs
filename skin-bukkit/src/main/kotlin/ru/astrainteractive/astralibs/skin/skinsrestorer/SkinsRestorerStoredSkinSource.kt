package ru.astrainteractive.astralibs.skin.skinsrestorer

import kotlin.jvm.optionals.getOrNull
import net.skinsrestorer.api.SkinsRestorer
import net.skinsrestorer.api.SkinsRestorerProvider
import net.skinsrestorer.api.property.SkinIdentifier
import net.skinsrestorer.api.property.SkinProperty
import ru.astrainteractive.astralibs.skin.api.SkinSource
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.astralibs.skin.model.SkinOwner
import ru.astrainteractive.astralibs.skin.skinsrestorer.SkinsRestorerErrorMapper.mapError
import ru.astrainteractive.astralibs.skin.util.isMojangAccount
import ru.astrainteractive.klibs.mikro.core.coroutines.propagateCancellationException

internal class SkinsRestorerStoredSkinSource(
    private val apiProvider: () -> SkinsRestorer = { SkinsRestorerProvider.get() }
) : SkinSource {
    override suspend fun loadSkin(owner: SkinOwner): Result<PlayerSkin?> {
        return runCatching {
            val api = apiProvider()
            val storedProperty = api.playerStorage
                .getSkinOfPlayer(owner.uuid)
                .getOrNull()
                ?: findMojangStoredSkin(api, owner)
            storedProperty?.let { property ->
                PlayerSkin(value = property.value, signature = property.signature)
            }
        }
            .propagateCancellationException()
            .mapError()
    }

    private fun findMojangStoredSkin(
        api: SkinsRestorer,
        owner: SkinOwner
    ): SkinProperty? {
        if (!owner.uuid.isMojangAccount()) return null
        return api.skinStorage
            .getSkinDataByIdentifier(SkinIdentifier.ofPlayer(owner.uuid))
            .getOrNull()
    }
}
