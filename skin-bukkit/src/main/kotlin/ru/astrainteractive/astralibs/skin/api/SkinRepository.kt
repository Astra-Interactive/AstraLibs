package ru.astrainteractive.astralibs.skin.api

import java.util.UUID
import kotlinx.coroutines.flow.StateFlow
import ru.astrainteractive.astralibs.lifecycle.Lifecycle
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.astralibs.skin.model.SkinOwner

public interface SkinRepository {
    public fun findCached(uuid: UUID): PlayerSkin?

    public val revision: StateFlow<Long>

    public fun request(requestKey: Any, owners: Collection<SkinOwner>)

    public fun cancelRequest(requestKey: Any)

    public fun warmUp(owners: Collection<SkinOwner>)

    public fun put(uuid: UUID, skin: PlayerSkin)

    public val lifecycle: Lifecycle
}
