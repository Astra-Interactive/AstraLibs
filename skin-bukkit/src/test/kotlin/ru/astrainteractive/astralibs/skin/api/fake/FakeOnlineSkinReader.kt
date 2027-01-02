package ru.astrainteractive.astralibs.skin.api.fake

import ru.astrainteractive.astralibs.skin.api.OnlineSkinReader
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList

internal class FakeOnlineSkinReader(
    private var handler: (UUID) -> PlayerSkin? = { null }
) : OnlineSkinReader {
    private val _recordedUuids = CopyOnWriteArrayList<UUID>()

    val recordedUuids: List<UUID>
        get() = _recordedUuids.toList()

    fun setHandler(newHandler: (UUID) -> PlayerSkin?) {
        handler = newHandler
    }

    fun clearRecorded() {
        _recordedUuids.clear()
    }

    override fun findOnlineSkin(uuid: UUID): PlayerSkin? {
        _recordedUuids.add(uuid)
        return handler(uuid)
    }
}
