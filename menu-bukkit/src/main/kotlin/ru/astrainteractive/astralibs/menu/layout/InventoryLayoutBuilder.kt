package ru.astrainteractive.astralibs.menu.layout

import ru.astrainteractive.astralibs.menu.layout.model.InvalidContentRowsError
import ru.astrainteractive.astralibs.menu.layout.model.InvalidRowWidthError
import ru.astrainteractive.astralibs.menu.layout.model.UnmappedLayoutSymbolError
import ru.astrainteractive.astralibs.menu.slot.InventorySlot
import ru.astrainteractive.klibs.mikro.core.logging.Logger
import ru.astrainteractive.klibs.mikro.core.logging.StubLogger

/** DSL builder for [InventoryLayout]. All rows must have the same width. */
public class InventoryLayoutBuilder<KEY, SLOT> {

    private val rows = mutableListOf<List<KEY>>()

    public fun row(vararg keys: KEY) {
        rows += keys.toList()
    }

    /** Appends a row of [size] slots all bound to [key]. */
    public fun row(size: Int, key: KEY) {
        rows += List(size) { key }
    }

    /**
     * Appends rows parsed from character [rows] using [mapping], logging an error and substituting
     * [fallback] for any unmapped symbol.
     */
    public fun pattern(
        vararg rows: String,
        mapping: Map<Char, KEY>,
        fallback: KEY,
        logger: Logger = StubLogger
    ) {
        rows.forEach { rowString ->
            val mappedRow = rowString.map { symbol ->
                if (symbol in mapping) {
                    mapping.getValue(symbol)
                } else {
                    logger.error {
                        "Unmapped symbol '$symbol' in layout row \"$rowString\", using fallback $fallback"
                    }
                    fallback
                }
            }
            this.rows += mappedRow
        }
    }

    public fun build(): InventoryLayout<KEY, SLOT> = DefaultInventoryLayout(rows)

    public companion object {
        public const val ROW_WIDTH: Int = 9
    }
}

public fun <KEY, SLOT> inventoryLayout(
    block: InventoryLayoutBuilder<KEY, SLOT>.() -> Unit
): InventoryLayout<KEY, SLOT> = InventoryLayoutBuilder<KEY, SLOT>()
    .apply(block)
    .build()

/** Shorthand for [inventoryLayout] with [InventorySlot] as the slot type. */
public fun <KEY> slotInventoryLayout(
    block: InventoryLayoutBuilder<KEY, InventorySlot>.() -> Unit
): InventoryLayout<KEY, InventorySlot> = inventoryLayout(block)

public fun <KEY, SLOT> patternInventoryLayout(
    vararg rows: String,
    mapping: Map<Char, KEY>
): Result<InventoryLayout<KEY, SLOT>> {
    if (rows.isEmpty()) return Result.success(DefaultInventoryLayout(slots = emptyList()))

    val expectedWidth = rows.first().length
    val mappedRows = rows.map { rowString ->
        if (rowString.length != expectedWidth) {
            return Result.failure(
                InvalidRowWidthError(expectedWidth = expectedWidth, actualWidth = rowString.length)
            )
        }
        rowString.map { symbol ->
            if (symbol !in mapping) {
                return Result.failure(
                    UnmappedLayoutSymbolError(symbol = symbol, row = rowString)
                )
            }
            mapping.getValue(symbol)
        }
    }
    return Result.success(DefaultInventoryLayout(slots = mappedRows.flatten()))
}

public fun <KEY> slotPatternInventoryLayout(
    vararg rows: String,
    mapping: Map<Char, KEY>
): Result<InventoryLayout<KEY, InventorySlot>> = patternInventoryLayout(
    rows = rows,
    mapping = mapping
)

/**
 * Builds a standard 9-column paged layout with [contentRows] rows of [contentKey] followed by [bottomRow].
 */
public fun <KEY> pagedInventoryLayout(
    contentRows: Int,
    contentKey: KEY,
    bottomRow: List<KEY>
): Result<InventoryLayout<KEY, InventorySlot>> {
    if (contentRows <= 0) {
        return Result.failure(InvalidContentRowsError(contentRows))
    }
    if (bottomRow.size != InventoryLayoutBuilder.ROW_WIDTH) {
        return Result.failure(
            InvalidRowWidthError(
                expectedWidth = InventoryLayoutBuilder.ROW_WIDTH,
                actualWidth = bottomRow.size
            )
        )
    }
    val contentRow = List(InventoryLayoutBuilder.ROW_WIDTH) { contentKey }
    val rows = List(contentRows) { contentRow } + listOf(bottomRow.toList())
    return Result.success(DefaultInventoryLayout(rows))
}
