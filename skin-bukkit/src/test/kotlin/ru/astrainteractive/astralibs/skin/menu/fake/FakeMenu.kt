package ru.astrainteractive.astralibs.skin.menu.fake

import kotlinx.coroutines.CoroutineScope
import net.kyori.adventure.text.Component
import org.bukkit.event.inventory.InventoryOpenEvent
import org.bukkit.inventory.Inventory
import ru.astrainteractive.astralibs.menu.core.Menu

internal class FakeMenu(
    override val menuScope: CoroutineScope
) : Menu() {
    override val title: Component = Component.empty()
    override val childComponents: List<CoroutineScope> = emptyList()

    override fun onInventoryOpenEvent(e: InventoryOpenEvent) = Unit

    override fun getInventory(): Inventory {
        error("Inventory is not used by FakeMenu")
    }
}
