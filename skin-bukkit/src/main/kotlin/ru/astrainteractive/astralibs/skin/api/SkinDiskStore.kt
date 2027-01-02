package ru.astrainteractive.astralibs.skin.api

import ru.astrainteractive.astralibs.skin.model.CachedSkin
import java.util.UUID

public interface SkinDiskStore {
    public suspend fun find(uuid: UUID): CachedSkin?

    public suspend fun save(uuid: UUID, entry: CachedSkin)

    public suspend fun prune(maxEntries: Int)
}
