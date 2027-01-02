package ru.astrainteractive.astralibs.skin.api

import ru.astrainteractive.astralibs.skin.model.CachedSkin
import java.util.UUID

internal interface CachedSkinRepository {
    suspend fun load(uuid: UUID): CachedSkin?

    suspend fun save(uuid: UUID, entry: CachedSkin)
}
