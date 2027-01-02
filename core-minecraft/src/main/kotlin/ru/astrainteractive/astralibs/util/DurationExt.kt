package ru.astrainteractive.astralibs.util

import kotlin.time.Duration

private const val MILLIS_PER_TICK = 50L

/** Converts this [Duration] to whole Minecraft server ticks (1 tick = 50 ms). */
public val Duration.inWholeTicks: Long
    get() = inWholeMilliseconds / MILLIS_PER_TICK
