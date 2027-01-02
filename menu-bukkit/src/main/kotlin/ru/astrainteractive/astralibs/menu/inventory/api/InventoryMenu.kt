package ru.astrainteractive.astralibs.menu.inventory.api

import org.bukkit.Bukkit
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.inventory.Inventory
import ru.astrainteractive.astralibs.menu.clicker.ClickListener
import ru.astrainteractive.astralibs.menu.clicker.DefaultClickListener
import ru.astrainteractive.astralibs.menu.core.Menu
import ru.astrainteractive.astralibs.menu.event.DefaultInventoryClickEvent
import ru.astrainteractive.astralibs.menu.inventory.model.InventorySize

/**
 * Default [Menu] backed by a chest-style Bukkit [Inventory].
 *
 * Requires a [DefaultInventoryClickEvent] listener registered once on plugin startup.
 */
public abstract class InventoryMenu : Menu() {

    public abstract val inventorySize: InventorySize

    /**
     * When `true`, click events in this inventory are cancelled before slot handlers run,
     * allowing individual handlers to opt out by setting `e.isCancelled = false`.
     */
    public open val cancelClicksByDefault: Boolean = false

    override val clickListener: ClickListener = DefaultClickListener()

    private val _inventory: Inventory by lazy {
        Bukkit.createInventory(this, inventorySize.size, title)
    }

    override fun getInventory(): Inventory = _inventory

    override fun onInventoryClickEvent(e: InventoryClickEvent) {
        if (cancelClicksByDefault) {
            e.isCancelled = true
        }
        super.onInventoryClickEvent(e)
    }
}
