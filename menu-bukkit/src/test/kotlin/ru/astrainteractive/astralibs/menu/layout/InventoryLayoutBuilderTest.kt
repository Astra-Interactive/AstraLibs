package ru.astrainteractive.astralibs.menu.layout

import ru.astrainteractive.astralibs.menu.fake.FakeLogger
import ru.astrainteractive.astralibs.menu.layout.model.InvalidContentRowsError
import ru.astrainteractive.astralibs.menu.layout.model.InvalidRowWidthError
import ru.astrainteractive.astralibs.menu.layout.model.UnmappedLayoutSymbolError
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

@Suppress("TestFunctionName")
class InventoryLayoutBuilderTest {

    @Test
    fun GIVEN_pattern_with_valid_mapping_WHEN_built_THEN_layout_and_indices_match() {
        val logger = FakeLogger()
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
                fallback = "fallback",
                logger = logger,
            )
        }

        assertEquals(9, layout.size)
        assertEquals(listOf(0, 1, 2, 3, 5, 7), layout.indicesOf("border"))
        assertEquals(listOf(4), layout.indicesOf("content"))
        assertEquals(listOf(6), layout.indicesOf("prev"))
        assertEquals(listOf(8), layout.indicesOf("next"))
        assertTrue(logger.errorMessages.isEmpty())
    }

    @Test
    fun GIVEN_pattern_with_unknown_symbol_WHEN_built_THEN_uses_fallback_and_logs_error() {
        val logger = FakeLogger()
        val mapping = mapOf('#' to "border")

        val layout = inventoryLayout<String, Unit> {
            pattern(
                "#?#",
                mapping = mapping,
                fallback = "empty",
                logger = logger,
            )
        }

        assertEquals(3, layout.size)
        assertEquals(listOf(0, 2), layout.indicesOf("border"))
        assertEquals(listOf(1), layout.indicesOf("empty"))
        assertEquals(1, logger.errorMessages.size)
        val logged = logger.errorMessages.single()
        assertTrue(logged.contains("'?'"))
        assertTrue(logged.contains("#?#"))
        assertTrue(logged.contains("empty"))
    }

    @Test
    fun GIVEN_valid_pattern_WHEN_pattern_inventory_layout_called_THEN_returns_success() {
        val mapping = mapOf(
            '#' to "border",
            '.' to "content",
        )

        val result = patternInventoryLayout<String, Unit>(
            "###",
            "#.#",
            mapping = mapping,
        )

        assertTrue(result.isSuccess)
        val layout = result.getOrThrow()
        assertEquals(6, layout.size)
        assertEquals(listOf(0, 1, 2, 3, 5), layout.indicesOf("border"))
        assertEquals(listOf(4), layout.indicesOf("content"))
    }

    @Test
    fun GIVEN_valid_pattern_WHEN_slot_pattern_inventory_layout_called_THEN_returns_success() {
        val mapping = mapOf('#' to "border", '.' to "content")

        val result = slotPatternInventoryLayout(
            "#.#",
            mapping = mapping,
        )

        assertTrue(result.isSuccess)
        val layout = result.getOrThrow()
        assertEquals(3, layout.size)
        assertEquals(listOf(1), layout.indicesOf("content"))
    }

    @Test
    fun GIVEN_unmapped_symbol_WHEN_pattern_inventory_layout_called_THEN_returns_unmapped_symbol_error() {
        val mapping = mapOf('#' to "border")

        val result = patternInventoryLayout<String, Unit>(
            "#?#",
            mapping = mapping,
        )

        assertTrue(result.isFailure)
        val error = assertIs<UnmappedLayoutSymbolError>(result.exceptionOrNull())
        assertEquals('?', error.symbol)
        assertEquals("#?#", error.row)
    }

    @Test
    fun GIVEN_mismatched_row_widths_WHEN_pattern_inventory_layout_called_THEN_returns_invalid_row_width_error() {
        val mapping = mapOf('#' to "border")

        val result = patternInventoryLayout<String, Unit>(
            "###",
            "##",
            mapping = mapping,
        )

        assertTrue(result.isFailure)
        val error = assertIs<InvalidRowWidthError>(result.exceptionOrNull())
        assertEquals(3, error.expectedWidth)
        assertEquals(2, error.actualWidth)
    }

    @Test
    fun GIVEN_valid_paged_layout_WHEN_built_THEN_returns_success_with_content_and_bottom_rows() {
        val bottomRow = listOf("prev", "fill", "fill", "fill", "close", "fill", "fill", "fill", "next")

        val result = pagedInventoryLayout(
            contentRows = 3,
            contentKey = "content",
            bottomRow = bottomRow,
        )

        assertTrue(result.isSuccess)
        val layout = result.getOrThrow()
        val expectedContentCount = 3 * InventoryLayoutBuilder.ROW_WIDTH
        assertEquals(expectedContentCount + InventoryLayoutBuilder.ROW_WIDTH, layout.size)
        assertEquals((0 until expectedContentCount).toList(), layout.indicesOf("content"))
        assertEquals(expectedContentCount, layout.firstIndexOf("prev"))
        assertEquals(expectedContentCount + 4, layout.firstIndexOf("close"))
        assertEquals(expectedContentCount + 8, layout.firstIndexOf("next"))
        assertEquals(listOf(28, 29, 30, 32, 33, 34), layout.indicesOf("fill"))
    }

    @Test
    fun GIVEN_zero_content_rows_WHEN_paged_layout_built_THEN_returns_invalid_content_rows_error() {
        val bottomRow = List(InventoryLayoutBuilder.ROW_WIDTH) { "fill" }

        val result = pagedInventoryLayout(
            contentRows = 0,
            contentKey = "content",
            bottomRow = bottomRow,
        )

        assertTrue(result.isFailure)
        val error = assertIs<InvalidContentRowsError>(result.exceptionOrNull())
        assertEquals(0, error.contentRows)
    }

    @Test
    fun GIVEN_negative_content_rows_WHEN_paged_layout_built_THEN_returns_invalid_content_rows_error() {
        val bottomRow = List(InventoryLayoutBuilder.ROW_WIDTH) { "fill" }

        val result = pagedInventoryLayout(
            contentRows = -2,
            contentKey = "content",
            bottomRow = bottomRow,
        )

        assertTrue(result.isFailure)
        val error = assertIs<InvalidContentRowsError>(result.exceptionOrNull())
        assertEquals(-2, error.contentRows)
    }

    @Test
    fun GIVEN_bottom_row_shorter_than_nine_WHEN_paged_layout_built_THEN_returns_invalid_row_width_error() {
        val bottomRow = List(InventoryLayoutBuilder.ROW_WIDTH - 1) { "fill" }

        val result = pagedInventoryLayout(
            contentRows = 1,
            contentKey = "content",
            bottomRow = bottomRow,
        )

        assertTrue(result.isFailure)
        val error = assertIs<InvalidRowWidthError>(result.exceptionOrNull())
        assertEquals(InventoryLayoutBuilder.ROW_WIDTH, error.expectedWidth)
        assertEquals(InventoryLayoutBuilder.ROW_WIDTH - 1, error.actualWidth)
    }

    @Test
    fun GIVEN_bottom_row_longer_than_nine_WHEN_paged_layout_built_THEN_returns_invalid_row_width_error() {
        val bottomRow = List(InventoryLayoutBuilder.ROW_WIDTH + 1) { "fill" }

        val result = pagedInventoryLayout(
            contentRows = 1,
            contentKey = "content",
            bottomRow = bottomRow,
        )

        assertTrue(result.isFailure)
        val error = assertIs<InvalidRowWidthError>(result.exceptionOrNull())
        assertEquals(InventoryLayoutBuilder.ROW_WIDTH, error.expectedWidth)
        assertEquals(InventoryLayoutBuilder.ROW_WIDTH + 1, error.actualWidth)
    }
}
