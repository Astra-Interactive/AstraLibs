package ru.astrainteractive.astralibs.server.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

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
    fun GIVEN_negative_amount_WHEN_splitIntoItemAmounts_called_THEN_throws_illegal_argument() {
        assertFailsWith<IllegalArgumentException> {
            splitIntoItemAmounts(amount = -1, maxStackSize = 64)
        }
    }

    @Test
    fun GIVEN_non_positive_max_stack_size_WHEN_splitIntoItemAmounts_called_THEN_throws_illegal_argument() {
        assertFailsWith<IllegalArgumentException> {
            splitIntoItemAmounts(amount = 10, maxStackSize = 0)
        }
        assertFailsWith<IllegalArgumentException> {
            splitIntoItemAmounts(amount = 10, maxStackSize = -5)
        }
    }
}
