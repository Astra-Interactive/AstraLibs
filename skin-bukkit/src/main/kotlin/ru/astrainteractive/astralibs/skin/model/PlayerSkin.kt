package ru.astrainteractive.astralibs.skin.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
public sealed interface PlayerSkin {
    public val value: String

    @Serializable
    @SerialName("signed")
    public data class Signed(
        @SerialName("value")
        override val value: String,
        @SerialName("signature")
        val signature: String
    ) : PlayerSkin

    @Serializable
    @SerialName("unsigned")
    public data class Unsigned(
        @SerialName("value")
        override val value: String
    ) : PlayerSkin
}
