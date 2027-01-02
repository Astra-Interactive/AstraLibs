package ru.astrainteractive.astralibs.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class DurationExtTest {
    @Test
    fun GIVEN_durations_WHEN_inWholeTicks_accessed_THEN_converts_at_50ms_per_tick() {
        assertEquals(0L, 0.milliseconds.inWholeTicks)
        assertEquals(1L, 50.milliseconds.inWholeTicks)
        assertEquals(10L, 500.milliseconds.inWholeTicks)
        assertEquals(20L, 1.seconds.inWholeTicks)
        assertEquals(1200L, 1.minutes.inWholeTicks)
    }

    @Test
    fun GIVEN_custom_tick_duration_WHEN_toWholeTicks_called_THEN_converts_using_custom_rate() {
        assertEquals(40L, 1.seconds.toWholeTicks(25.milliseconds))
        assertEquals(2L, 50.milliseconds.toWholeTicks(25.milliseconds))
    }

    @Test
    fun GIVEN_non_positive_tick_duration_WHEN_toWholeTicks_called_THEN_returns_zero() {
        assertEquals(0L, 1.seconds.toWholeTicks(Duration.ZERO))
        assertEquals(0L, 1.seconds.toWholeTicks((-50).milliseconds))
    }
}
