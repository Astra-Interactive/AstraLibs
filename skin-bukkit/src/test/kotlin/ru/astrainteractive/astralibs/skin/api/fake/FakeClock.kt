package ru.astrainteractive.astralibs.skin.api.fake

import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Instant

internal class FakeClock(
    private var current: Instant = Instant.fromEpochMilliseconds(1_700_000_000_000L)
) : Clock {
    override fun now(): Instant = current

    fun advanceBy(duration: Duration) {
        current += duration
    }
}
