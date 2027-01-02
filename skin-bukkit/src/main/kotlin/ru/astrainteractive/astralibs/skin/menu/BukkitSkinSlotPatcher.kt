package ru.astrainteractive.astralibs.skin.menu

import java.util.UUID
import org.bukkit.Material
import org.bukkit.inventory.meta.SkullMeta
import ru.astrainteractive.astralibs.menu.core.Menu
import ru.astrainteractive.astralibs.skin.api.SkinSlotPatcher
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.astralibs.skin.util.applySkin

public class BukkitSkinSlotPatcher : SkinSlotPatcher {
    override fun patch(menu: Menu, slotIndex: Int, uuid: UUID, skin: PlayerSkin): Boolean {
        val item = menu.inventory.getItem(slotIndex) ?: return false
        if (item.type != Material.PLAYER_HEAD) return false
        val edited = item.editMeta(SkullMeta::class.java) { meta ->
            meta.applySkin(uuid, skin)
        }
        if (!edited) return false
        menu.inventory.setItem(slotIndex, item)
        return true
    }
}
