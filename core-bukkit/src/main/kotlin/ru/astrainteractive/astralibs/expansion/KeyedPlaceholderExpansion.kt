package ru.astrainteractive.astralibs.expansion

import org.bukkit.OfflinePlayer

/**
 * [KPlaceholderExpansion] that dispatches placeholder requests to [entries] by exact [PlaceholderEntry.key]
 * match first, then by longest `<key>_` prefix match.
 */
public open class KeyedPlaceholderExpansion(
    identifier: String,
    author: String,
    version: String,
    private val entries: List<PlaceholderEntry>
) : KPlaceholderExpansion(identifier, author, version) {
    override fun onRequest(player: OfflinePlayer?, params: String): String? {
        val exactMatch = entries.firstOrNull { entry -> entry.key == params }
        if (exactMatch != null) return exactMatch.resolve(player, "")

        val prefixMatch = entries
            .filter { entry -> params.startsWith("${entry.key}_") }
            .maxByOrNull { entry -> entry.key.length }
            ?: return null

        return prefixMatch.resolve(player, params.removePrefix("${prefixMatch.key}_"))
    }
}
