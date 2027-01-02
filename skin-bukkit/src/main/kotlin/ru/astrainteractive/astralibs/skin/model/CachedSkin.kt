package ru.astrainteractive.astralibs.skin.model

import kotlin.time.Instant

public data class CachedSkin(
    val skin: PlayerSkin,
    val updatedAt: Instant
)
