package ru.astrainteractive.astralibs.server.util

import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.PlayerInventory
import org.mockito.Mockito.mock
import org.mockito.Mockito.verifyNoInteractions
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class InventoryExtTest {
    @Test
    fun GIVEN_zero_amount_WHEN_splitIntoItemAmounts_called_THEN_returns_empty_list() {
        assertEquals(emptyList(), splitIntoItemAmounts(amount = 0, maxStackSize = 64))
    }

    @Test
    fun GIVEN_exact_stack_amount_WHEN_splitIntoItemAmounts_called_THEN_returns_single_full_stack() {
        assertEquals(listOf(64), splitIntoItemAmounts(amount = 64, maxStackSize = 64))
    }

    @Test
    fun GIVEN_amount_with_remainder_one_WHEN_splitIntoItemAmounts_called_THEN_returns_full_stack_and_remainder() {
        assertEquals(listOf(64, 1), splitIntoItemAmounts(amount = 65, maxStackSize = 64))
    }

    @Test
    fun GIVEN_multiple_stacks_with_remainder_WHEN_splitIntoItemAmounts_called_THEN_returns_all_stacks() {
        assertEquals(listOf(64, 64, 2), splitIntoItemAmounts(amount = 130, maxStackSize = 64))
    }

    @Test
    fun GIVEN_negative_amount_WHEN_splitIntoItemAmounts_called_THEN_returns_empty_list() {
        assertEquals(emptyList(), splitIntoItemAmounts(amount = -1, maxStackSize = 64))
    }

    @Test
    fun GIVEN_non_positive_max_stack_size_WHEN_splitIntoItemAmounts_called_THEN_coerces_max_stack_size_to_one() {
        assertEquals(listOf(1, 1, 1), splitIntoItemAmounts(amount = 3, maxStackSize = 0))
        assertEquals(listOf(1, 1, 1), splitIntoItemAmounts(amount = 3, maxStackSize = -5))
    }

    @Test
    fun GIVEN_non_positive_amount_WHEN_takeExact_called_THEN_returns_safely_without_touching_inventory() {
        val inventory = mock(PlayerInventory::class.java)
        val template = mock(ItemStack::class.java)

        assertFalse(inventory.takeExact(template, amount = -1))
        assertTrue(inventory.takeExact(template, amount = 0))
        verifyNoInteractions(inventory)
    }

    @Test
    fun GIVEN_non_positive_amount_WHEN_giveOrDrop_called_THEN_returns_zero_without_touching_player() {
        val player = mock(Player::class.java)
        val item = mock(ItemStack::class.java)

        assertEquals(0, player.giveOrDrop(item, amount = -1))
        assertEquals(0, player.giveOrDrop(item, amount = 0))
        verifyNoInteractions(player)
    }
}
