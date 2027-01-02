package ru.astrainteractive.astralibs.economy.model

public sealed class CurrencyIdError(message: String) : Exception(message)

public class BlankCurrencyIdError : CurrencyIdError("CurrencyId must not be blank")
