package ru.astrainteractive.astralibs.skin.model

internal sealed interface SkinWorkSignal {
    data object Storage : SkinWorkSignal

    data object Network : SkinWorkSignal
}
