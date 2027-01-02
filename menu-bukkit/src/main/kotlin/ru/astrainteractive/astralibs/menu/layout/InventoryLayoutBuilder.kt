package ru.astrainteractive.astralibs.menu.layout

import ru.astrainteractive.astralibs.menu.slot.InventorySlot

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
     * Appends rows parsed from character [rows] using [mapping].
     *
     * @throws IllegalArgumentException if any character is absent from [mapping].
     */
    public fun pattern(vararg rows: String, mapping: Map<Char, KEY>) {
        rows.forEach { rowString ->
            val mappedRow = rowString.map { symbol ->
                require(symbol in mapping) {
                    "Unmapped symbol '$symbol' in layout row \"$rowString\""
                }
                mapping.getValue(symbol)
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

/**
 * Builds a standard 9-column paged layout with [contentRows] rows of [contentKey] followed by [bottomRow].
 *
 * @throws IllegalArgumentException if [contentRows] is not positive or [bottomRow] does not have 9 elements.
 */
public fun <KEY> pagedInventoryLayout(
    contentRows: Int,
    contentKey: KEY,
    bottomRow: List<KEY>
): InventoryLayout<KEY, InventorySlot> {
    require(contentRows > 0) {
        "contentRows must be positive, got $contentRows"
    }
    require(bottomRow.size == InventoryLayoutBuilder.ROW_WIDTH) {
        "bottomRow must have exactly ${InventoryLayoutBuilder.ROW_WIDTH} elements, got ${bottomRow.size}"
    }
    val contentRow = List(InventoryLayoutBuilder.ROW_WIDTH) { contentKey }
    val rows = List(contentRows) { contentRow } + listOf(bottomRow.toList())
    return DefaultInventoryLayout(rows)
}
