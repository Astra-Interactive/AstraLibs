package ru.astrainteractive.astralibs.economy

/** Resolves an [EconomyFacade] for a specific [CurrencyId] or falls back to the default provider. */
public interface CurrencyEconomyProviderResolver {
    /** Returns the [EconomyFacade] registered for [currencyId], or `null` if none matches. */
    public fun findByCurrencyId(currencyId: CurrencyId): EconomyFacade?

    /** Returns the default [EconomyFacade], or `null` if no economy provider is available. */
    public fun findDefault(): EconomyFacade?

    /**
     * Returns the provider for [currencyId] when non-null and registered, otherwise falls back to [findDefault].
     */
    public fun resolve(currencyId: CurrencyId?): EconomyFacade? = currencyId?.let(::findByCurrencyId) ?: findDefault()
}
