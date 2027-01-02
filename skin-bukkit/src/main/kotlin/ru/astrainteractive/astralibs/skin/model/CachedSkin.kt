package ru.astrainteractive.astralibs.skin.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.time.Instant

@Serializable
internal data class CachedSkin(
    @SerialName("skin")
    val skin: PlayerSkin,
    @SerialName("updated_at")
    val updatedAt: Instant
)
