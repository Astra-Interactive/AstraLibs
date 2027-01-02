package ru.astrainteractive.astralibs.lifecycle.util

import ru.astrainteractive.astralibs.lifecycle.model.ActiveLifecycleEntry
import ru.astrainteractive.astralibs.lifecycle.model.ReactiveLifecycleState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class ReactiveLifecycleStateExtTest {
    @Test
    fun GIVEN_stopped_state_WHEN_start_THEN_marks_running_and_increments_epoch() {
        val initial = ReactiveLifecycleState<String>(isRunning = false, epoch = 0L, active = null)

        val started = initial.start()

        assertTrue(started.isRunning)
        assertEquals(1L, started.epoch)
        assertNull(started.active)
    }

    @Test
    fun GIVEN_running_state_WHEN_start_THEN_returns_same_state_unchanged() {
        val entry = ActiveLifecycleEntry(epoch = 2L, instance = "active")
        val running = ReactiveLifecycleState(isRunning = true, epoch = 2L, active = entry)

        val result = running.start()

        assertSame(running, result)
    }

    @Test
    fun GIVEN_running_state_with_active_entry_WHEN_stop_THEN_clears_active_and_increments_epoch() {
        val entry = ActiveLifecycleEntry(epoch = 3L, instance = "active")
        val running = ReactiveLifecycleState(isRunning = true, epoch = 3L, active = entry)

        val stopped = running.stop()

        assertFalse(stopped.isRunning)
        assertEquals(4L, stopped.epoch)
        assertNull(stopped.active)
    }

    @Test
    fun GIVEN_stopped_state_WHEN_stop_THEN_increments_epoch_and_remains_stopped() {
        val stopped = ReactiveLifecycleState<String>(isRunning = false, epoch = 4L, active = null)

        val next = stopped.stop()

        assertFalse(next.isRunning)
        assertEquals(5L, next.epoch)
        assertNull(next.active)
    }

    @Test
    fun GIVEN_running_state_matching_epoch_WHEN_publish_THEN_sets_active_entry() {
        val running = ReactiveLifecycleState<String>(isRunning = true, epoch = 1L, active = null)
        val entry = ActiveLifecycleEntry(epoch = 1L, instance = "instance")

        val published = running.publish(entry)

        assertEquals(entry, published.active)
        assertTrue(published.isRunning)
        assertEquals(1L, published.epoch)
    }

    @Test
    fun GIVEN_running_state_with_newer_epoch_WHEN_publish_stale_entry_THEN_ignores_entry() {
        val currentEntry = ActiveLifecycleEntry(epoch = 2L, instance = "current")
        val running = ReactiveLifecycleState(isRunning = true, epoch = 2L, active = currentEntry)
        val staleEntry = ActiveLifecycleEntry(epoch = 1L, instance = "stale")

        val result = running.publish(staleEntry)

        assertSame(running, result)
    }

    @Test
    fun GIVEN_stopped_state_WHEN_publish_THEN_ignores_entry() {
        val stopped = ReactiveLifecycleState<String>(isRunning = false, epoch = 1L, active = null)
        val entry = ActiveLifecycleEntry(epoch = 1L, instance = "instance")

        val result = stopped.publish(entry)

        assertSame(stopped, result)
    }

    @Test
    fun GIVEN_active_entry_matching_epoch_WHEN_clear_epoch_THEN_clears_active_entry() {
        val entry = ActiveLifecycleEntry(epoch = 2L, instance = "active")
        val state = ReactiveLifecycleState(isRunning = true, epoch = 2L, active = entry)

        val cleared = state.clearEpoch(2L)

        assertNull(cleared.active)
        assertTrue(cleared.isRunning)
        assertEquals(2L, cleared.epoch)
    }

    @Test
    fun GIVEN_active_entry_from_other_epoch_WHEN_clear_epoch_THEN_preserves_active_entry() {
        val entry = ActiveLifecycleEntry(epoch = 3L, instance = "active")
        val state = ReactiveLifecycleState(isRunning = true, epoch = 3L, active = entry)

        val result = state.clearEpoch(2L)

        assertSame(state, result)
    }

    @Test
    fun GIVEN_running_and_stopped_states_WHEN_is_epoch_active_THEN_true_only_when_running_and_epoch_matches() {
        val running = ReactiveLifecycleState<String>(isRunning = true, epoch = 5L, active = null)
        val stopped = ReactiveLifecycleState<String>(isRunning = false, epoch = 5L, active = null)

        assertTrue(running.isEpochActive(5L))
        assertFalse(running.isEpochActive(4L))
        assertFalse(stopped.isEpochActive(5L))
    }
}
