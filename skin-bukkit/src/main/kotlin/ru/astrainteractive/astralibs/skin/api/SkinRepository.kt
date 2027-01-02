package ru.astrainteractive.astralibs.skin.api

import kotlinx.coroutines.flow.StateFlow
import ru.astrainteractive.astralibs.lifecycle.Lifecycle
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.astralibs.skin.model.SkinOwner
import java.util.UUID

public interface SkinRepository {
    public val revision: StateFlow<Long>
    public val lifecycle: Lifecycle

    public fun findCached(uuid: UUID): PlayerSkin?

    public fun request(requestKey: Any, owners: Collection<SkinOwner>)

    public fun cancelRequest(requestKey: Any)

    public fun warmUp(owners: Collection<SkinOwner>)

    public fun put(uuid: UUID, skin: PlayerSkin)
}
