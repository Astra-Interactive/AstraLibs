package ru.astrainteractive.astralibs.skin.decorator

import ru.astrainteractive.astralibs.skin.api.SkinSource
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.astralibs.skin.model.SkinOwner

internal class CompositeSkinSource(
    private val sources: List<SkinSource>
) : SkinSource {
    override suspend fun loadSkin(owner: SkinOwner): Result<PlayerSkin?> {
        var lastError: Throwable? = null
        sources.forEach { source ->
            val result = source.loadSkin(owner)
            if (result.isFailure) {
                lastError = result.exceptionOrNull()
                return@forEach
            }
            val skin = result.getOrNull() ?: return@forEach
            return Result.success(skin)
        }
        return lastError?.let(Result.Companion::failure) ?: Result.success(null)
    }
}
