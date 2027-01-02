@file:Suppress("PackageDependencyCycle")

package ru.astrainteractive.astralibs.skin.skinsrestorer

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import net.skinsrestorer.api.SkinsRestorerProvider
import net.skinsrestorer.api.exception.DataRequestException
import ru.astrainteractive.astralibs.skin.api.SkinSource
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.astralibs.skin.model.SkinApiDisabledError
import ru.astrainteractive.astralibs.skin.model.SkinApiIncompatibleError
import ru.astrainteractive.astralibs.skin.model.SkinNotFoundError
import ru.astrainteractive.astralibs.skin.model.SkinOwner
import ru.astrainteractive.astralibs.skin.model.SkinRequestError
import ru.astrainteractive.astralibs.skin.model.SkinUnknownError
import ru.astrainteractive.astralibs.skin.util.isMojangAccount
import ru.astrainteractive.klibs.mikro.core.coroutines.propagateCancellationException
import kotlin.jvm.optionals.getOrNull

internal class SkinsRestorerSkinSource(
    private val ioDispatcher: CoroutineDispatcher
) : SkinSource {
    override suspend fun loadSkin(owner: SkinOwner): Result<PlayerSkin> {
        return withContext(ioDispatcher) {
            runCatching {
                SkinsRestorerProvider.get()
                    .playerStorage
                    .getSkinForPlayer(
                        owner.uuid,
                        owner.name,
                        owner.uuid.isMojangAccount()
                    )
                    .getOrNull()
                    ?.let { property ->
                        val signature = property.signature.takeIf(String::isNotBlank)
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
                            Result.failure(SkinNotFoundError("SkinsRestorer returned no skin for ${owner.name}"))
                        }
                    },
                    onFailure = { t ->
                        val error = when (t) {
                            is LinkageError -> SkinApiIncompatibleError(t)
                            is IllegalStateException -> SkinApiDisabledError(t)
                            is DataRequestException -> SkinRequestError(t)
                            else -> SkinUnknownError(t)
                        }
                        Result.failure(error)
                    }
                )
        }
    }
}
