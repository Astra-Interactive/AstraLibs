package ru.astrainteractive.astralibs.util

import net.kyori.adventure.util.Ticks
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/** Standard Minecraft server tick duration (50 ms at 20 TPS). */
public val STANDARD_TICK_DURATION: Duration = Ticks.SINGLE_TICK_DURATION_MS.milliseconds

/** Converts this [Duration] to whole Minecraft server ticks at the standard tick rate. */
public val Duration.inWholeTicks: Long
    get() = toWholeTicks()

/**
 * Converts this [Duration] to whole server ticks using [tickDuration].
 *
 * Returns `0L` when [tickDuration] is not positive.
 */
public fun Duration.toWholeTicks(tickDuration: Duration = STANDARD_TICK_DURATION): Long {
    if (tickDuration <= Duration.ZERO) return 0L
    return (this / tickDuration).toLong()
}
