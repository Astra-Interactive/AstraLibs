package ru.astrainteractive.astralibs.skin.api.fake

import ru.astrainteractive.astralibs.skin.api.SkinDiskStore
import ru.astrainteractive.astralibs.skin.model.CachedSkin
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

internal class FakeSkinDiskStore(
    private var saveHandler: (suspend (UUID, CachedSkin) -> Unit)? = null
) : SkinDiskStore {
    private val entries = ConcurrentHashMap<UUID, CachedSkin>()
    private val _findCalls = CopyOnWriteArrayList<UUID>()
    private val _saveCalls = CopyOnWriteArrayList<UUID>()
    private val _pruneCalls = CopyOnWriteArrayList<Int>()

    val findCalls: List<UUID>
        get() = _findCalls.toList()

    val saveCalls: List<UUID>
        get() = _saveCalls.toList()

    val pruneCalls: List<Int>
        get() = _pruneCalls.toList()

    fun setSaveHandler(handler: (suspend (UUID, CachedSkin) -> Unit)?) {
        saveHandler = handler
    }

    fun clearRecorded() {
        _findCalls.clear()
        _saveCalls.clear()
        _pruneCalls.clear()
    }

    override suspend fun find(uuid: UUID): CachedSkin? {
        _findCalls.add(uuid)
        return entries[uuid]
    }

    override suspend fun save(uuid: UUID, entry: CachedSkin) {
        _saveCalls.add(uuid)
        val customHandler = saveHandler
        if (customHandler != null) {
            customHandler(uuid, entry)
            return
        }
        entries[uuid] = entry
    }

    override suspend fun prune(maxEntries: Int) {
        _pruneCalls.add(maxEntries)
    }
}
