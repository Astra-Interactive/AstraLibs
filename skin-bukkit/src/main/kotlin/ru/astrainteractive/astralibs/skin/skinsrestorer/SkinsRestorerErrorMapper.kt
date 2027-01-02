package ru.astrainteractive.astralibs.skin.skinsrestorer

import net.skinsrestorer.api.exception.DataRequestException
import ru.astrainteractive.astralibs.skin.model.SkinApiDisabledError
import ru.astrainteractive.astralibs.skin.model.SkinApiIncompatibleError
import ru.astrainteractive.astralibs.skin.model.SkinLookupError
import ru.astrainteractive.astralibs.skin.model.SkinRequestError
import ru.astrainteractive.astralibs.skin.model.SkinUnknownError

internal object SkinsRestorerErrorMapper {
    fun map(throwable: Throwable): SkinLookupError {
        return when (throwable) {
            is LinkageError -> SkinApiIncompatibleError(throwable)
            is IllegalStateException -> SkinApiDisabledError(throwable)
            is DataRequestException -> SkinRequestError(throwable)
            else -> SkinUnknownError(throwable)
        }
    }

    fun <T> Result<T>.mapError(): Result<T> {
        return fold(
            onSuccess = Result.Companion::success,
            onFailure = { throwable -> Result.failure(map(throwable)) }
        )
    }
}
