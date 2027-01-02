package ru.astrainteractive.astralibs.menu.layout

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

@Suppress("TestFunctionName")
class InventoryLayoutBuilderTest {

    @Test
    fun GIVEN_pattern_with_valid_mapping_WHEN_built_THEN_layout_and_indices_match() {
        val mapping = mapOf(
            '#' to "border",
            '.' to "content",
            '<' to "prev",
            '>' to "next",
        )

        val layout = inventoryLayout<String, Unit> {
            pattern(
                "###",
                "#.#",
                "<#>",
                mapping = mapping,
            )
        }

        assertEquals(9, layout.size)
        assertEquals(listOf(0, 1, 2, 3, 5, 7), layout.indicesOf("border"))
        assertEquals(listOf(4), layout.indicesOf("content"))
        assertEquals(listOf(6), layout.indicesOf("prev"))
        assertEquals(listOf(8), layout.indicesOf("next"))
    }

    @Test
    fun GIVEN_pattern_with_unknown_symbol_WHEN_built_THEN_throws_illegal_argument() {
        val mapping = mapOf('#' to "border")

        assertFailsWith<IllegalArgumentException> {
            inventoryLayout<String, Unit> {
                pattern(
                    "#?#",
                    mapping = mapping,
                )
            }
        }
    }

    @Test
    fun GIVEN_pattern_with_mismatched_row_widths_WHEN_built_THEN_throws_illegal_argument() {
        val mapping = mapOf('#' to "border")

        assertFailsWith<IllegalArgumentException> {
            inventoryLayout<String, Unit> {
                pattern(
                    "###",
                    "##",
                    mapping = mapping,
                )
            }
        }
    }

    @Test
    fun GIVEN_valid_paged_layout_WHEN_built_THEN_has_content_rows_and_bottom_row() {
        val bottomRow = listOf("prev", "fill", "fill", "fill", "close", "fill", "fill", "fill", "next")

        val layout = pagedInventoryLayout(
            contentRows = 3,
            contentKey = "content",
            bottomRow = bottomRow,
        )

        val expectedContentCount = 3 * InventoryLayoutBuilder.ROW_WIDTH
        assertEquals(expectedContentCount + InventoryLayoutBuilder.ROW_WIDTH, layout.size)
        assertEquals((0 until expectedContentCount).toList(), layout.indicesOf("content"))
        assertEquals(expectedContentCount, layout.firstIndexOf("prev"))
        assertEquals(expectedContentCount + 4, layout.firstIndexOf("close"))
        assertEquals(expectedContentCount + 8, layout.firstIndexOf("next"))
        assertEquals(listOf(28, 29, 30, 32, 33, 34), layout.indicesOf("fill"))
    }

    @Test
    fun GIVEN_zero_content_rows_WHEN_paged_layout_built_THEN_throws_illegal_argument() {
        val bottomRow = List(InventoryLayoutBuilder.ROW_WIDTH) { "fill" }

        assertFailsWith<IllegalArgumentException> {
            pagedInventoryLayout(
                contentRows = 0,
                contentKey = "content",
                bottomRow = bottomRow,
            )
        }
    }

    @Test
    fun GIVEN_negative_content_rows_WHEN_paged_layout_built_THEN_throws_illegal_argument() {
        val bottomRow = List(InventoryLayoutBuilder.ROW_WIDTH) { "fill" }

        assertFailsWith<IllegalArgumentException> {
            pagedInventoryLayout(
                contentRows = -2,
                contentKey = "content",
                bottomRow = bottomRow,
            )
        }
    }

    @Test
    fun GIVEN_bottom_row_shorter_than_nine_WHEN_paged_layout_built_THEN_throws_illegal_argument() {
        val bottomRow = List(InventoryLayoutBuilder.ROW_WIDTH - 1) { "fill" }

        assertFailsWith<IllegalArgumentException> {
            pagedInventoryLayout(
                contentRows = 1,
                contentKey = "content",
                bottomRow = bottomRow,
            )
        }
    }

    @Test
    fun GIVEN_bottom_row_longer_than_nine_WHEN_paged_layout_built_THEN_throws_illegal_argument() {
        val bottomRow = List(InventoryLayoutBuilder.ROW_WIDTH + 1) { "fill" }

        assertFailsWith<IllegalArgumentException> {
            pagedInventoryLayout(
                contentRows = 1,
                contentKey = "content",
                bottomRow = bottomRow,
            )
        }
    }
}
