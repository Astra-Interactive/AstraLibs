package ru.astrainteractive.astralibs.skin.api

import java.util.UUID
import ru.astrainteractive.astralibs.skin.model.CachedSkin

public interface SkinDiskStore {
    public suspend fun loadAll(): Map<UUID, CachedSkin>

    public suspend fun find(uuid: UUID): CachedSkin?

    public suspend fun save(uuid: UUID, entry: CachedSkin)

    public suspend fun prune(maxEntries: Int)
}
