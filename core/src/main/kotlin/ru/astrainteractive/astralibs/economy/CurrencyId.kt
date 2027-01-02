package ru.astrainteractive.astralibs.economy

import kotlinx.serialization.Serializable
import ru.astrainteractive.astralibs.economy.model.BlankCurrencyIdError

/** Identifier of a currency provider, matched against a provider's currency name. */
@Serializable
@JvmInline
public value class CurrencyId(public val value: String) {
    public companion object {
        /**
         * Parses [raw] into a [CurrencyId].
         *
         * @return failure with [BlankCurrencyIdError] if [raw] is blank
         */
        public fun parse(raw: String): Result<CurrencyId> {
            if (raw.isBlank()) return Result.failure(BlankCurrencyIdError())
            return Result.success(CurrencyId(raw))
        }
    }
}
