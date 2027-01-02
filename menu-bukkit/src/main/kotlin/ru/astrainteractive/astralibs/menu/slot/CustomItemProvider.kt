package ru.astrainteractive.astralibs.menu.slot

import org.bukkit.inventory.ItemStack

public interface CustomItemProvider {
    public val providerId: String
    public fun findItem(id: String): ItemStack?
}
