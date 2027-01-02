package ru.astrainteractive.astralibs.server.util

import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.PlayerInventory

/**
 * Splits [amount] into stack sizes no larger than [maxStackSize].
 *
 * Returns an empty list when [amount] is not positive; non-positive [maxStackSize] values are coerced to `1`.
 */
public fun splitIntoItemAmounts(amount: Int, maxStackSize: Int): List<Int> {
    if (amount <= 0) return emptyList()
    val effectiveMaxStackSize = maxStackSize.coerceAtLeast(1)
    val fullStacks = amount / effectiveMaxStackSize
    val remainder = amount % effectiveMaxStackSize
    return buildList(fullStacks + if (remainder > 0) 1 else 0) {
        repeat(fullStacks) { add(effectiveMaxStackSize) }
        if (remainder > 0) add(remainder)
    }
}

/**
 * Clones this [ItemStack] into stacks totaling [amount], each bounded by [ItemStack.getMaxStackSize].
 *
 * Returns an empty list when [amount] is not positive.
 */
public fun ItemStack.splitIntoStacks(amount: Int): List<ItemStack> {
    return splitIntoItemAmounts(amount = amount, maxStackSize = maxStackSize.coerceAtLeast(1))
        .map { part -> clone().apply { this.amount = part } }
}

/** Counts the total quantity of items in storage slots similar to [template]. */
public fun PlayerInventory.countSimilar(template: ItemStack): Int {
    return storageContents
        .filterNotNull()
        .filter(template::isSimilar)
        .sumOf(ItemStack::getAmount)
}

/**
 * Atomically removes [amount] items similar to [template] if the inventory holds enough; returns `false`
 * without modifying the inventory when [amount] is negative or the inventory holds fewer items than [amount].
 */
public fun PlayerInventory.takeExact(template: ItemStack, amount: Int): Boolean {
    if (amount < 0) return false
    if (amount == 0) return true
    if (countSimilar(template) < amount) return false
    template.splitIntoStacks(amount).forEach { stack -> removeItem(stack) }
    return true
}

/**
 * Adds [amount] copies of [item] to this player's inventory and drops any overflow at the player's location.
 *
 * @param ownerOnly when `true`, marks dropped overflow items as owned by this player
 * @return total count of items that did not fit and were dropped, or `0` when [amount] is not positive
 */
public fun Player.giveOrDrop(
    item: ItemStack,
    amount: Int,
    ownerOnly: Boolean = true
): Int {
    if (amount <= 0) return 0
    var droppedCount = 0
    item.splitIntoStacks(amount).forEach { stack ->
        val leftovers = inventory.addItem(stack).values
        leftovers.forEach { leftover ->
            val dropped = world.dropItemNaturally(location, leftover)
            if (ownerOnly) dropped.owner = uniqueId
            droppedCount += leftover.amount
        }
    }
    return droppedCount
}
