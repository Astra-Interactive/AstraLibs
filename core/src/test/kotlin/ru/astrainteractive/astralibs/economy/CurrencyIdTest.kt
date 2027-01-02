package ru.astrainteractive.astralibs.economy

import com.charleskorn.kaml.Yaml
import kotlinx.serialization.Serializable
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

class CurrencyIdTest {
    @Serializable
    private data class CurrencyHolder(val id: CurrencyId)

    private class FakeResolver(
        private val byId: Map<CurrencyId, EconomyFacade>,
        private val defaultProvider: EconomyFacade?
    ) : CurrencyEconomyProviderResolver {
        val requestedIds = mutableListOf<CurrencyId>()
        var defaultCalls = 0

        override fun findByCurrencyId(currencyId: CurrencyId): EconomyFacade? {
            requestedIds += currencyId
            return byId[currencyId]
        }

        override fun findDefault(): EconomyFacade? {
            defaultCalls++
            return defaultProvider
        }
    }

    @Test
    fun GIVEN_empty_value_WHEN_creating_currency_id_THEN_throws_illegal_argument() {
        assertFailsWith<IllegalArgumentException> {
            CurrencyId("")
        }
    }

    @Test
    fun GIVEN_blank_value_WHEN_creating_currency_id_THEN_throws_illegal_argument() {
        assertFailsWith<IllegalArgumentException> {
            CurrencyId("   \t\n")
        }
    }

    @Test
    fun GIVEN_valid_currency_id_WHEN_serialized_and_deserialized_THEN_value_is_preserved() {
        val original = CurrencyHolder(id = CurrencyId("usd"))
        val encoded = Yaml.default.encodeToString(CurrencyHolder.serializer(), original)
        val decoded = Yaml.default.decodeFromString(CurrencyHolder.serializer(), encoded)

        assertEquals(original, decoded)
        assertEquals("usd", decoded.id.value)
    }

    @Test
    fun GIVEN_registered_currency_id_WHEN_resolve_called_THEN_returns_matching_provider_without_calling_default() {
        val usdProvider = EmptyEconomyFacade()
        val defaultProvider = EmptyEconomyFacade()
        val resolver = FakeResolver(
            byId = mapOf(CurrencyId("usd") to usdProvider),
            defaultProvider = defaultProvider
        )

        val resolved = resolver.resolve(CurrencyId("usd"))

        assertSame(usdProvider, resolved)
        assertEquals(listOf(CurrencyId("usd")), resolver.requestedIds)
        assertEquals(0, resolver.defaultCalls)
    }

    @Test
    fun GIVEN_null_currency_id_WHEN_resolve_called_THEN_returns_default_provider() {
        val defaultProvider = EmptyEconomyFacade()
        val resolver = FakeResolver(
            byId = emptyMap(),
            defaultProvider = defaultProvider
        )

        val resolved = resolver.resolve(null)

        assertSame(defaultProvider, resolved)
        assertEquals(emptyList(), resolver.requestedIds)
        assertEquals(1, resolver.defaultCalls)
    }

    @Test
    fun GIVEN_missing_currency_id_WHEN_resolve_called_THEN_falls_back_to_default_provider() {
        val defaultProvider = EmptyEconomyFacade()
        val resolver = FakeResolver(
            byId = emptyMap(),
            defaultProvider = defaultProvider
        )

        val resolved = resolver.resolve(CurrencyId("eur"))

        assertSame(defaultProvider, resolved)
        assertEquals(listOf(CurrencyId("eur")), resolver.requestedIds)
        assertEquals(1, resolver.defaultCalls)
    }
}
