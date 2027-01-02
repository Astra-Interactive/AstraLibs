package ru.astrainteractive.astralibs.lifecycle.util

import ru.astrainteractive.astralibs.lifecycle.model.ReactiveLifecycleState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class ReactiveLifecycleStateExtTest {
    @Test
    fun GIVEN_stopped_state_WHEN_start_THEN_transitions_to_running_idle_with_incremented_epoch() {
        val initial: ReactiveLifecycleState<String> = ReactiveLifecycleState.Stopped(epoch = 0L)

        val started = initial.start()

        assertEquals(ReactiveLifecycleState.Running.Idle(epoch = 1L), started)
        assertNull(started.activeOrNull())
    }

    @Test
    fun GIVEN_running_idle_state_WHEN_start_THEN_returns_same_state_unchanged() {
        val running: ReactiveLifecycleState<String> = ReactiveLifecycleState.Running.Idle(epoch = 2L)

        val result = running.start()

        assertSame(running, result)
    }

    @Test
    fun GIVEN_running_active_state_WHEN_start_THEN_returns_same_state_unchanged() {
        val running: ReactiveLifecycleState<String> = ReactiveLifecycleState.Running.Active(
            epoch = 2L,
            instance = "active"
        )

        val result = running.start()

        assertSame(running, result)
    }

    @Test
    fun GIVEN_running_active_state_WHEN_stop_THEN_transitions_to_stopped_with_incremented_epoch() {
        val running: ReactiveLifecycleState<String> = ReactiveLifecycleState.Running.Active(
            epoch = 3L,
            instance = "active"
        )

        val stopped = running.stop()

        assertEquals(ReactiveLifecycleState.Stopped(epoch = 4L), stopped)
        assertNull(stopped.activeOrNull())
    }

    @Test
    fun GIVEN_running_idle_state_WHEN_stop_THEN_transitions_to_stopped_with_incremented_epoch() {
        val running: ReactiveLifecycleState<String> = ReactiveLifecycleState.Running.Idle(epoch = 3L)

        val stopped = running.stop()

        assertEquals(ReactiveLifecycleState.Stopped(epoch = 4L), stopped)
        assertNull(stopped.activeOrNull())
    }

    @Test
    fun GIVEN_stopped_state_WHEN_stop_THEN_increments_epoch_and_remains_stopped() {
        val stopped: ReactiveLifecycleState<String> = ReactiveLifecycleState.Stopped(epoch = 4L)

        val next = stopped.stop()

        assertEquals(ReactiveLifecycleState.Stopped(epoch = 5L), next)
        assertNull(next.activeOrNull())
    }

    @Test
    fun GIVEN_running_idle_matching_epoch_WHEN_publish_THEN_transitions_to_running_active() {
        val running: ReactiveLifecycleState<String> = ReactiveLifecycleState.Running.Idle(epoch = 1L)

        val published = running.publish(epoch = 1L, instance = "instance")

        val expected = ReactiveLifecycleState.Running.Active(epoch = 1L, instance = "instance")
        assertEquals(expected, published)
        assertEquals(expected, published.activeOrNull())
    }

    @Test
    fun GIVEN_running_active_matching_epoch_WHEN_publish_THEN_replaces_active_instance() {
        val running: ReactiveLifecycleState<String> = ReactiveLifecycleState.Running.Active(
            epoch = 1L,
            instance = "first"
        )

        val published = running.publish(epoch = 1L, instance = "second")

        assertEquals(ReactiveLifecycleState.Running.Active(epoch = 1L, instance = "second"), published)
    }

    @Test
    fun GIVEN_running_state_with_newer_epoch_WHEN_publish_stale_epoch_THEN_ignores_entry() {
        val running: ReactiveLifecycleState<String> = ReactiveLifecycleState.Running.Active(
            epoch = 2L,
            instance = "current"
        )

        val result = running.publish(epoch = 1L, instance = "stale")

        assertSame(running, result)
    }

    @Test
    fun GIVEN_stopped_state_WHEN_publish_THEN_ignores_entry_and_carries_no_active_instance() {
        val stopped: ReactiveLifecycleState<String> = ReactiveLifecycleState.Stopped(epoch = 1L)

        val result = stopped.publish(epoch = 1L, instance = "instance")

        assertSame(stopped, result)
        assertNull(result.activeOrNull())
    }

    @Test
    fun GIVEN_running_active_matching_epoch_WHEN_clear_epoch_THEN_transitions_to_running_idle() {
        val state: ReactiveLifecycleState<String> = ReactiveLifecycleState.Running.Active(
            epoch = 2L,
            instance = "active"
        )

        val cleared = state.clearEpoch(2L)

        assertEquals(ReactiveLifecycleState.Running.Idle(epoch = 2L), cleared)
        assertNull(cleared.activeOrNull())
    }

    @Test
    fun GIVEN_running_active_from_other_epoch_WHEN_clear_epoch_THEN_preserves_active_entry() {
        val state: ReactiveLifecycleState<String> = ReactiveLifecycleState.Running.Active(
            epoch = 3L,
            instance = "active"
        )

        val result = state.clearEpoch(2L)

        assertSame(state, result)
    }

    @Test
    fun GIVEN_idle_or_stopped_state_WHEN_clear_epoch_THEN_returns_same_state_unchanged() {
        val idle: ReactiveLifecycleState<String> = ReactiveLifecycleState.Running.Idle(epoch = 2L)
        val stopped: ReactiveLifecycleState<String> = ReactiveLifecycleState.Stopped(epoch = 2L)

        assertSame(idle, idle.clearEpoch(2L))
        assertSame(stopped, stopped.clearEpoch(2L))
    }

    @Test
    fun GIVEN_running_and_stopped_states_WHEN_is_epoch_active_THEN_true_only_when_running_and_epoch_matches() {
        val idle: ReactiveLifecycleState<String> = ReactiveLifecycleState.Running.Idle(epoch = 5L)
        val active: ReactiveLifecycleState<String> = ReactiveLifecycleState.Running.Active(
            epoch = 5L,
            instance = "active"
        )
        val stopped: ReactiveLifecycleState<String> = ReactiveLifecycleState.Stopped(epoch = 5L)

        assertTrue(idle.isEpochActive(5L))
        assertFalse(idle.isEpochActive(4L))
        assertTrue(active.isEpochActive(5L))
        assertFalse(active.isEpochActive(4L))
        assertFalse(stopped.isEpochActive(5L))
    }

    @Test
    fun GIVEN_each_state_variant_WHEN_active_or_null_THEN_returns_entry_only_for_running_active() {
        val stopped: ReactiveLifecycleState<String> = ReactiveLifecycleState.Stopped(epoch = 1L)
        val idle: ReactiveLifecycleState<String> = ReactiveLifecycleState.Running.Idle(epoch = 1L)
        val active = ReactiveLifecycleState.Running.Active(epoch = 1L, instance = "active")

        assertNull(stopped.activeOrNull())
        assertNull(idle.activeOrNull())
        assertSame(active, active.activeOrNull())
    }
}
