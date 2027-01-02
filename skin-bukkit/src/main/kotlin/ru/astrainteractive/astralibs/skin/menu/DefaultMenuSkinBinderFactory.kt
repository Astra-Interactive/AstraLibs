package ru.astrainteractive.astralibs.skin.menu

import ru.astrainteractive.astralibs.skin.api.MenuSkinBinder
import ru.astrainteractive.astralibs.skin.api.SkinRepository
import ru.astrainteractive.astralibs.skin.api.SkinSlotPatcher

public class DefaultMenuSkinBinderFactory(
    private val skinRepository: SkinRepository,
    private val slotPatcher: SkinSlotPatcher = BukkitSkinSlotPatcher()
) : MenuSkinBinder.Factory {
    override fun create(): MenuSkinBinder {
        return DefaultMenuSkinBinder(
            skinRepository = skinRepository,
            slotPatcher = slotPatcher
        )
    }
}
