package ru.astrainteractive.astralibs.expansion

import org.bukkit.OfflinePlayer

/** A single keyed placeholder resolved by [KeyedPlaceholderExpansion]. */
public interface PlaceholderEntry {
    public val key: String

    /**
     * Resolves the placeholder value for [player].
     *
     * @param params suffix after `<key>_`, or `""` on an exact match
     */
    public fun resolve(player: OfflinePlayer?, params: String): String?
}
