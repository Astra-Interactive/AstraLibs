package ru.astrainteractive.astralibs.expansion

import org.bukkit.OfflinePlayer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class KeyedPlaceholderExpansionTest {
    private class StubEntry(
        override val key: String,
        private val onResolve: (OfflinePlayer?, String) -> String?
    ) : PlaceholderEntry {
        override fun resolve(player: OfflinePlayer?, params: String): String? = onResolve(player, params)
    }

    @Test
    fun GIVEN_keyed_expansion_WHEN_persist_called_THEN_returns_true() {
        val expansion = KeyedPlaceholderExpansion(
            identifier = "test",
            author = "author",
            version = "1.0.0",
            entries = emptyList()
        )

        assertTrue(expansion.persist())
    }

    @Test
    fun GIVEN_exact_key_match_WHEN_onRequest_called_THEN_passes_empty_params() {
        var receivedParams: String? = null
        val expansion = KeyedPlaceholderExpansion(
            identifier = "test",
            author = "author",
            version = "1.0.0",
            entries = listOf(
                StubEntry("balance") { _, params ->
                    receivedParams = params
                    "100"
                }
            )
        )

        val result = expansion.onRequest(null, "balance")

        assertEquals("100", result)
        assertEquals("", receivedParams)
    }

    @Test
    fun GIVEN_prefixed_key_WHEN_onRequest_called_THEN_passes_suffix_without_underscore() {
        var receivedParams: String? = null
        val expansion = KeyedPlaceholderExpansion(
            identifier = "test",
            author = "author",
            version = "1.0.0",
            entries = listOf(
                StubEntry("balance") { _, params ->
                    receivedParams = params
                    "currency:$params"
                }
            )
        )

        val result = expansion.onRequest(null, "balance_usd")

        assertEquals("currency:usd", result)
        assertEquals("usd", receivedParams)
    }

    @Test
    fun GIVEN_competing_prefixes_WHEN_onRequest_called_THEN_selects_longest_matching_prefix() {
        var matchedKey: String? = null
        var receivedParams: String? = null
        val expansion = KeyedPlaceholderExpansion(
            identifier = "test",
            author = "author",
            version = "1.0.0",
            entries = listOf(
                StubEntry("balance") { _, params ->
                    matchedKey = "balance"
                    receivedParams = params
                    "short"
                },
                StubEntry("balance_formatted") { _, params ->
                    matchedKey = "balance_formatted"
                    receivedParams = params
                    "long"
                }
            )
        )

        val result = expansion.onRequest(null, "balance_formatted_usd")

        assertEquals("long", result)
        assertEquals("balance_formatted", matchedKey)
        assertEquals("usd", receivedParams)
    }

    @Test
    fun GIVEN_unknown_key_WHEN_onRequest_called_THEN_returns_null() {
        val expansion = KeyedPlaceholderExpansion(
            identifier = "test",
            author = "author",
            version = "1.0.0",
            entries = listOf(
                StubEntry("balance") { _, _ -> "100" }
            )
        )

        assertNull(expansion.onRequest(null, "unknown"))
    }
}
