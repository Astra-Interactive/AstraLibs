package ru.astrainteractive.astralibs.server.util

import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.PlayerInventory

/**
 * Splits [amount] into stack sizes no larger than [maxStackSize].
 *
 * @throws IllegalArgumentException if [amount] is negative or [maxStackSize] is not positive
 */
public fun splitIntoItemAmounts(amount: Int, maxStackSize: Int): List<Int> {
    require(amount >= 0) { "Amount must be non-negative, got $amount" }
    require(maxStackSize > 0) { "Max stack size must be positive, got $maxStackSize" }
    if (amount == 0) return emptyList()
    val fullStacks = amount / maxStackSize
    val remainder = amount % maxStackSize
    return buildList(fullStacks + if (remainder > 0) 1 else 0) {
        repeat(fullStacks) { add(maxStackSize) }
        if (remainder > 0) add(remainder)
    }
}

/**
 * Clones this [ItemStack] into stacks totaling [amount], each bounded by [ItemStack.getMaxStackSize].
 *
 * @throws IllegalArgumentException if [amount] is negative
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
 * without modifying the inventory otherwise.
 *
 * @throws IllegalArgumentException if [amount] is negative
 */
public fun PlayerInventory.takeExact(template: ItemStack, amount: Int): Boolean {
    require(amount >= 0) { "Amount must be non-negative, got $amount" }
    if (amount == 0) return true
    if (countSimilar(template) < amount) return false
    template.splitIntoStacks(amount).forEach { stack -> removeItem(stack) }
    return true
}

/**
 * Adds [amount] copies of [item] to this player's inventory and drops any overflow at the player's location.
 *
 * @param ownerOnly when `true`, marks dropped overflow items as owned by this player
 * @return total count of items that did not fit and were dropped
 * @throws IllegalArgumentException if [amount] is negative
 */
public fun Player.giveOrDrop(
    item: ItemStack,
    amount: Int,
    ownerOnly: Boolean = true
): Int {
    require(amount >= 0) { "Amount must be non-negative, got $amount" }
    if (amount == 0) return 0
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
