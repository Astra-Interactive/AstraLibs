package ru.astrainteractive.astralibs.skin.api.fake

import ru.astrainteractive.astralibs.skin.api.CachedSkinRepository
import ru.astrainteractive.astralibs.skin.model.CachedSkin
import java.util.UUID

internal class FakeCachedSkinRepository : CachedSkinRepository {
    val entries: MutableMap<UUID, CachedSkin> = mutableMapOf()
    var saveCount: Int = 0
        private set

    override suspend fun load(uuid: UUID): CachedSkin? = entries[uuid]

    override suspend fun save(uuid: UUID, entry: CachedSkin) {
        entries[uuid] = entry
        saveCount += 1
    }
}
