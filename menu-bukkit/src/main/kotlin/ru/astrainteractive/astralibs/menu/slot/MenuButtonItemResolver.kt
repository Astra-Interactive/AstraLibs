package ru.astrainteractive.astralibs.menu.slot

import org.bukkit.inventory.ItemStack

public fun interface MenuButtonItemResolver {
    public fun resolve(config: MenuButtonConfig): ItemStack
}
