@file:Suppress("TestFunctionName")

package ru.astrainteractive.astralibs.lifecycle

import ru.astrainteractive.astralibs.service.fake.FakeLogger
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

class CompositeLifecycleTest {
    private fun recordingLifecycle(name: String, events: MutableList<String>): Lifecycle = Lifecycle.Lambda(
        onEnable = { events.add("enable:$name") },
        onReload = { events.add("reload:$name") },
        onDisable = { events.add("disable:$name") }
    )

    @Test
    fun GIVEN_children_WHEN_on_enable_and_on_reload_THEN_invoked_in_forward_order() {
        val events = mutableListOf<String>()
        val composite = CompositeLifecycle(
            children = listOf(
                recordingLifecycle("a", events),
                recordingLifecycle("b", events),
                recordingLifecycle("c", events)
            )
        )

        composite.onEnable()
        composite.onReload()

        assertContentEquals(
            listOf("enable:a", "enable:b", "enable:c", "reload:a", "reload:b", "reload:c"),
            events
        )
    }

    @Test
    fun GIVEN_children_WHEN_on_disable_THEN_invoked_in_reverse_order() {
        val events = mutableListOf<String>()
        val composite = CompositeLifecycle(
            children = listOf(
                recordingLifecycle("a", events),
                recordingLifecycle("b", events),
                recordingLifecycle("c", events)
            )
        )

        composite.onDisable()

        assertContentEquals(listOf("disable:c", "disable:b", "disable:a"), events)
    }

    @Test
    fun GIVEN_failing_child_WHEN_on_disable_THEN_remaining_children_still_disabled_in_reverse_order() {
        val events = mutableListOf<String>()
        val logger = FakeLogger()
        val failure = IllegalStateException("disable boom")
        val composite = CompositeLifecycle(
            children = listOf(
                recordingLifecycle("a", events),
                Lifecycle.Lambda(
                    onDisable = {
                        events.add("disable:b")
                        throw failure
                    }
                ),
                recordingLifecycle("c", events)
            ),
            logger = logger
        )

        composite.onDisable()

        assertContentEquals(listOf("disable:c", "disable:b", "disable:a"), events)
        assertEquals(listOf<Throwable?>(failure), logger.errors)
    }
}
