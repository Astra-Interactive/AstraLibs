package ru.astrainteractive.astralibs.menu.layout.model

public sealed class InventoryLayoutError(message: String) : Exception(message)

public class UnmappedLayoutSymbolError(
    public val symbol: Char,
    public val row: String
) : InventoryLayoutError("Unmapped symbol '$symbol' in layout row \"$row\"")

public class InvalidContentRowsError(
    public val contentRows: Int
) : InventoryLayoutError("contentRows must be positive, got $contentRows")

public class InvalidRowWidthError(
    public val expectedWidth: Int,
    public val actualWidth: Int
) : InventoryLayoutError("Expected row width $expectedWidth, got $actualWidth")
