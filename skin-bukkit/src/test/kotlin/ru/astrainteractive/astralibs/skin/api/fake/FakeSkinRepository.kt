package ru.astrainteractive.astralibs.skin.api.fake

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import ru.astrainteractive.astralibs.lifecycle.Lifecycle
import ru.astrainteractive.astralibs.skin.api.SkinRepository
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.astralibs.skin.model.SkinOwner
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

internal class FakeSkinRepository : SkinRepository {
    private val skins = ConcurrentHashMap<UUID, PlayerSkin>()
    private val _revision = MutableStateFlow(0L)
    private val _findCachedCalls = CopyOnWriteArrayList<UUID>()
    private val _requests = CopyOnWriteArrayList<RecordedRequest>()
    private val _cancelledKeys = CopyOnWriteArrayList<Any>()
    private val _warmUpCalls = CopyOnWriteArrayList<List<SkinOwner>>()

    override val revision: StateFlow<Long> = _revision.asStateFlow()
    override val lifecycle: Lifecycle = Lifecycle.Empty

    val findCachedCalls: List<UUID>
        get() = _findCachedCalls.toList()

    val requests: List<RecordedRequest>
        get() = _requests.toList()

    val cancelledKeys: List<Any>
        get() = _cancelledKeys.toList()

    val warmUpCalls: List<List<SkinOwner>>
        get() = _warmUpCalls.toList()

    fun seedSkin(uuid: UUID, skin: PlayerSkin) {
        skins[uuid] = skin
    }

    fun emitRevision() {
        _revision.update { current -> current + 1L }
    }

    fun clearRecorded() {
        _findCachedCalls.clear()
        _requests.clear()
        _cancelledKeys.clear()
        _warmUpCalls.clear()
    }

    override fun findCached(uuid: UUID): PlayerSkin? {
        _findCachedCalls.add(uuid)
        return skins[uuid]
    }

    override fun request(requestKey: Any, owners: Collection<SkinOwner>) {
        _requests.add(RecordedRequest(requestKey = requestKey, owners = owners.toList()))
    }

    override fun cancelRequest(requestKey: Any) {
        _cancelledKeys.add(requestKey)
    }

    override fun warmUp(owners: Collection<SkinOwner>) {
        _warmUpCalls.add(owners.toList())
    }

    override fun put(uuid: UUID, skin: PlayerSkin) {
        val previous = skins.put(uuid, skin)
        if (previous != skin) {
            _revision.update { current -> current + 1L }
        }
    }

    data class RecordedRequest(
        val requestKey: Any,
        val owners: List<SkinOwner>
    )
}
