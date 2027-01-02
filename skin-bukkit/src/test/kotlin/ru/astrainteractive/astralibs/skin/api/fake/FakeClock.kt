package ru.astrainteractive.astralibs.skin.api.fake

import java.util.concurrent.atomic.AtomicReference
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Instant

internal class FakeClock(
    initial: Instant = Instant.fromEpochMilliseconds(DEFAULT_EPOCH_MILLIS)
) : Clock {
    private val current = AtomicReference(initial)

    fun advanceBy(duration: Duration) {
        current.updateAndGet { instant -> instant + duration }
    }

    fun setNow(instant: Instant) {
        current.set(instant)
    }

    override fun now(): Instant = current.get()

    private companion object {
        const val DEFAULT_EPOCH_MILLIS: Long = 1_000L
    }
}
