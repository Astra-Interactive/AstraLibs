package ru.astrainteractive.astralibs.skin.model

import kotlin.time.Instant

internal data class SkinCachePutResult(
    val changed: Boolean,
    val shouldPersist: Boolean,
    val needsEviction: Boolean,
    val persistedAt: Instant?
)
