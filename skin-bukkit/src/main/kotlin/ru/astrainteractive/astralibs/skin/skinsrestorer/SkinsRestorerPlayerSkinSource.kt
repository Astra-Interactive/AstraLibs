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

internal class SkinsRestorerPlayerSkinSource(
    private val isPluginEnabled: () -> Boolean = {
        Bukkit.getPluginManager().isPluginEnabled("SkinsRestorer")
    },
    private val apiProvider: () -> SkinsRestorer = { SkinsRestorerProvider.get() }
) : SkinSource {
    override suspend fun loadSkin(owner: SkinOwner): Result<PlayerSkin?> {
        if (!isPluginEnabled()) return Result.success(null)
        if (owner.uuid.isMojangAccount() || owner.name.isBlank()) return Result.success(null)
        return runCatching {
            val api = apiProvider()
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
            .mapError()
    }
}
