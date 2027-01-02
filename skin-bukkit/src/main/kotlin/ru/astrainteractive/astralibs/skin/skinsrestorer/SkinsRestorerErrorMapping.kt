package ru.astrainteractive.astralibs.skin.skinsrestorer

import net.skinsrestorer.api.exception.DataRequestException
import ru.astrainteractive.astralibs.skin.model.SkinApiDisabledError
import ru.astrainteractive.astralibs.skin.model.SkinApiIncompatibleError
import ru.astrainteractive.astralibs.skin.model.SkinLookupError
import ru.astrainteractive.astralibs.skin.model.SkinRequestError
import ru.astrainteractive.astralibs.skin.model.SkinUnknownError

internal fun toSkinLookupError(t: Throwable): SkinLookupError {
    return when (t) {
        is LinkageError -> SkinApiIncompatibleError(t)
        is IllegalStateException -> SkinApiDisabledError(t)
        is DataRequestException -> SkinRequestError(t)
        else -> SkinUnknownError(t)
    }
}

internal fun <T> resolveSkinsRestorerResult(result: Result<T>): Result<T> {
    return result.fold(
        onSuccess = Result.Companion::success,
        onFailure = { t -> Result.failure(toSkinLookupError(t)) }
    )
}
