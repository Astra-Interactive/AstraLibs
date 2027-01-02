package ru.astrainteractive.astralibs.util

import kotlin.test.Test
import kotlin.test.assertEquals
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
}
