package ru.astrainteractive.astralibs.skin.skinsrestorer

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import net.skinsrestorer.api.SkinsRestorerProvider
import net.skinsrestorer.api.exception.DataRequestException
import ru.astrainteractive.astralibs.skin.api.SkinSource
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.astralibs.skin.model.SkinApiDisabledError
import ru.astrainteractive.astralibs.skin.model.SkinApiIncompatibleError
import ru.astrainteractive.astralibs.skin.model.SkinOwner
import ru.astrainteractive.astralibs.skin.model.SkinRequestError
import ru.astrainteractive.astralibs.skin.model.SkinUnknownError
import ru.astrainteractive.klibs.mikro.core.coroutines.propagateCancellationException
import kotlin.Result.Companion.success
import kotlin.jvm.optionals.getOrNull

private const val LOOKUP_PARALLELISM = 8

internal class SkinsRestorerSkinSource(
    ioDispatcher: CoroutineDispatcher
) : SkinSource {
    private val lookupDispatcher = ioDispatcher.limitedParallelism(LOOKUP_PARALLELISM)

    override suspend fun loadSkin(owner: SkinOwner): Result<PlayerSkin?> {
        return withContext(lookupDispatcher) {
            runCatching {
                SkinsRestorerProvider.get()
                    .playerStorage
                    .getSkinForPlayer(owner.uuid, owner.name)
                    .getOrNull()
                    ?.let { property -> PlayerSkin(value = property.value, signature = property.signature) }
            }
                .propagateCancellationException()
                .fold(
                    onSuccess = ::success,
                    onFailure = { t ->
                        val lookupError = when (t) {
                            is LinkageError -> SkinApiIncompatibleError(t)
                            is IllegalStateException -> SkinApiDisabledError(t)
                            is DataRequestException -> SkinRequestError(t)
                            else -> SkinUnknownError(t)
                        }
                        Result.failure(lookupError)
                    }
                )
        }
    }
}
