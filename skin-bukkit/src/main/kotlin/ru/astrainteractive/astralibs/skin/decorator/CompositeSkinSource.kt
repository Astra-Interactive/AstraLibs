package ru.astrainteractive.astralibs.skin.decorator

import ru.astrainteractive.astralibs.skin.api.SkinSource
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.astralibs.skin.model.SkinOwner

internal class CompositeSkinSource(
    private val sources: List<SkinSource>
) : SkinSource {
    override suspend fun loadSkin(owner: SkinOwner): Result<PlayerSkin?> {
        val errors = mutableListOf<Throwable>()
        sources.forEach { source ->
            val result = source.loadSkin(owner)
            val t = result.exceptionOrNull()
            if (t != null) {
                errors.add(t)
                return@forEach
            }
            val skin = result.getOrNull() ?: return@forEach
            return Result.success(skin)
        }
        return errors.lastOrNull()?.let(Result.Companion::failure) ?: Result.success(null)
    }
}
