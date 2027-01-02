package ru.astrainteractive.astralibs.economy

import kotlinx.serialization.Serializable

/** Identifier of a currency provider, matched against a provider's currency name. */
@Serializable
@JvmInline
public value class CurrencyId(public val value: String) {
    init {
        require(value.isNotBlank()) { "CurrencyId must not be blank" }
    }
}
