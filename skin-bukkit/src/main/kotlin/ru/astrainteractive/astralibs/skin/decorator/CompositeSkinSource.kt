package ru.astrainteractive.astralibs.skin.decorator

import ru.astrainteractive.astralibs.skin.api.SkinSource
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.astralibs.skin.model.SkinOwner
import ru.astrainteractive.astralibs.skin.model.SkinSourcesEmptyError

internal class CompositeSkinSource(
    private val sources: List<SkinSource>
) : SkinSource {
    override suspend fun loadSkin(owner: SkinOwner): Result<PlayerSkin> {
        return sources
            .map { source ->
                val result = source.loadSkin(owner)
                if (result.isSuccess) return result
                result
            }
            .lastOrNull()
            ?: Result.failure(SkinSourcesEmptyError())
    }
}
