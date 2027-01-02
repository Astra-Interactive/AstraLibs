package ru.astrainteractive.astralibs.skin.api.fake

import ru.astrainteractive.astralibs.skin.api.SkinSource
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.astralibs.skin.model.SkinOwner
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList

internal class FakeSkinSource(
    private var handler: suspend (SkinOwner) -> Result<PlayerSkin?> = { Result.success(null) }
) : SkinSource {
    private val _recordedOwners = CopyOnWriteArrayList<SkinOwner>()

    val recordedOwners: List<SkinOwner>
        get() = _recordedOwners.toList()

    val recordedUuids: List<UUID>
        get() = _recordedOwners.map(SkinOwner::uuid)

    fun setHandler(newHandler: suspend (SkinOwner) -> Result<PlayerSkin?>) {
        handler = newHandler
    }

    fun clearRecorded() {
        _recordedOwners.clear()
    }

    override suspend fun loadSkin(owner: SkinOwner): Result<PlayerSkin?> {
        _recordedOwners.add(owner)
        return handler(owner)
    }
}
