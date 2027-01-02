package ru.astrainteractive.astralibs.skin.decorator

import ru.astrainteractive.astralibs.skin.api.SkinSource
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.astralibs.skin.model.SkinOwner

internal class CompositeSkinSource(
    private val sources: List<SkinSource>
) : SkinSource {
    override suspend fun loadSkin(owner: SkinOwner): Result<PlayerSkin?> {
        var lastError: Throwable? = null
        for (source in sources) {
            val result = source.loadSkin(owner)
            if (result.isSuccess) {
                val skin = result.getOrNull()
                if (skin != null) return Result.success(skin)
            } else {
                lastError = result.exceptionOrNull()
            }
        }
        return if (lastError != null) Result.failure(lastError) else Result.success(null)
    }
}
