package ru.astrainteractive.astralibs.skin.api

import ru.astrainteractive.astralibs.menu.core.Menu
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.astralibs.skin.model.SkinOwner
import java.util.UUID

public interface MenuSkinBinder {
    public fun findCached(uuid: UUID): PlayerSkin?

    public fun attach(menu: Menu)

    public fun updateSlots(menu: Menu, headSlots: Map<Int, SkinOwner>)

    public fun clear()

    public fun interface Factory {
        public operator fun invoke(): MenuSkinBinder
    }
}
