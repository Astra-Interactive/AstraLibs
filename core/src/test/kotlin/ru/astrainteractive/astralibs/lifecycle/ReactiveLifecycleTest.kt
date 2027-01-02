@file:Suppress("TestFunctionName")

package ru.astrainteractive.astralibs.lifecycle

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import ru.astrainteractive.astralibs.service.fake.FakeLogger
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame

@OptIn(ExperimentalCoroutinesApi::class)
class ReactiveLifecycleTest {
    private class FakeInstance(
        val id: Int,
        val events: MutableList<String>,
        private val failOnEnable: Boolean = false
    ) : Lifecycle {
        override fun onEnable() {
            events.add("enable:$id")
            if (failOnEnable) error("enable failed for $id")
        }

        override fun onReload() {
            events.add("reload:$id")
        }

        override fun onDisable() {
            events.add("disable:$id")
        }
    }

    @Test
    fun GIVEN_enabled_flow_true_WHEN_on_enable_THEN_instance_created_enabled_and_exposed() = runTest {
        val events = mutableListOf<String>()
        val enabledFlow = MutableStateFlow(true)
        var nextId = 0
        val reactive = ReactiveLifecycle(
            enabledFlow = enabledFlow,
            scope = backgroundScope,
            lifecycleSelector = { instance -> instance },
            factory = { FakeInstance(++nextId, events) }
        )

        reactive.onEnable()
        runCurrent()

        val active = reactive.activeState.value
        assertEquals(1, active?.id)
        assertContentEquals(listOf("enable:1"), events)
    }

    @Test
    fun GIVEN_active_lifecycle_WHEN_toggled_off_and_on_THEN_old_disabled_and_new_created() = runTest {
        val events = mutableListOf<String>()
        val enabledFlow = MutableStateFlow(true)
        var nextId = 0
        val reactive = ReactiveLifecycle(
            enabledFlow = enabledFlow,
            scope = backgroundScope,
            lifecycleSelector = { instance -> instance },
            factory = { FakeInstance(++nextId, events) }
        )

        reactive.onEnable()
        runCurrent()
        val first = reactive.activeState.value

        enabledFlow.value = false
        runCurrent()
        assertNull(reactive.activeState.value)

        enabledFlow.value = true
        runCurrent()
        val second = reactive.activeState.value

        assertEquals(2, second?.id)
        assertNotSame(first, second)
        assertContentEquals(listOf("enable:1", "disable:1", "enable:2"), events)
    }

    @Test
    fun GIVEN_active_and_inactive_states_WHEN_on_reload_THEN_forwards_only_when_active() = runTest {
        val events = mutableListOf<String>()
        val enabledFlow = MutableStateFlow(false)
        var nextId = 0
        val reactive = ReactiveLifecycle(
            enabledFlow = enabledFlow,
            scope = backgroundScope,
            lifecycleSelector = { instance -> instance },
            factory = { FakeInstance(++nextId, events) }
        )

        reactive.onEnable()
        runCurrent()
        reactive.onReload()
        assertContentEquals(emptyList(), events)

        enabledFlow.value = true
        runCurrent()
        reactive.onReload()
        assertContentEquals(listOf("enable:1", "reload:1"), events)
    }

    @Test
    fun GIVEN_active_lifecycle_WHEN_on_disable_THEN_disables_synchronously_and_ignores_future_true() = runTest {
        val events = mutableListOf<String>()
        val enabledFlow = MutableStateFlow(true)
        var nextId = 0
        val reactive = ReactiveLifecycle(
            enabledFlow = enabledFlow,
            scope = backgroundScope,
            lifecycleSelector = { instance -> instance },
            factory = { FakeInstance(++nextId, events) }
        )

        reactive.onEnable()
        runCurrent()
        assertEquals(1, reactive.activeState.value?.id)

        reactive.onDisable()
        assertNull(reactive.activeState.value)
        assertContentEquals(listOf("enable:1", "disable:1"), events)

        enabledFlow.value = false
        runCurrent()
        enabledFlow.value = true
        runCurrent()

        assertNull(reactive.activeState.value)
        assertEquals(1, nextId)
        assertContentEquals(listOf("enable:1", "disable:1"), events)
    }

    @Test
    fun GIVEN_derived_lifecycle_WHEN_parent_toggles_or_recreates_THEN_child_follows_parent_instance() {
        val dispatcher = StandardTestDispatcher()
        return runDerivedTest(TestScope(dispatcher))
    }

    private fun runDerivedTest(testScope: TestScope): TestResult = testScope.runTest {
        val events = mutableListOf<String>()
        val parentEnabled = MutableStateFlow(true)
        val childEnabled = MutableStateFlow(true)
        var nextParentId = 0
        var nextChildId = 0

        val parent = ReactiveLifecycle(
            enabledFlow = parentEnabled,
            scope = backgroundScope,
            lifecycleSelector = { instance -> instance },
            factory = { FakeInstance(++nextParentId, events) }
        )
        val childParents = mutableListOf<FakeInstance>()
        val child = parent.derive(
            enabledFlow = childEnabled,
            scope = backgroundScope,
            lifecycleSelector = { instance -> instance },
            factory = { parentInstance ->
                childParents.add(parentInstance)
                FakeInstance(100 + ++nextChildId, events)
            }
        )

        parent.onEnable()
        child.onEnable()
        runCurrent()

        val firstParent = parent.activeState.value
        val firstChild = child.activeState.value
        assertEquals(1, firstParent?.id)
        assertEquals(101, firstChild?.id)
        assertSame(firstParent, childParents.last())

        childEnabled.value = false
        runCurrent()
        assertNull(child.activeState.value)
        assertSame(firstParent, parent.activeState.value)

        childEnabled.value = true
        runCurrent()
        assertEquals(102, child.activeState.value?.id)

        parentEnabled.value = false
        runCurrent()
        assertNull(parent.activeState.value)
        assertNull(child.activeState.value)

        parentEnabled.value = true
        runCurrent()
        val secondParent = parent.activeState.value
        val thirdChild = child.activeState.value
        assertEquals(2, secondParent?.id)
        assertEquals(103, thirdChild?.id)
        assertNotSame(firstParent, secondParent)
        assertSame(secondParent, childParents.last())
    }

    @Test
    fun GIVEN_factory_failure_WHEN_enabled_THEN_active_state_null_and_recovers_on_next_true() = runTest {
        val events = mutableListOf<String>()
        val logger = FakeLogger()
        val enabledFlow = MutableStateFlow(true)
        var shouldFail = true
        var nextId = 0
        val reactive = ReactiveLifecycle(
            enabledFlow = enabledFlow,
            scope = backgroundScope,
            logger = logger,
            lifecycleSelector = { instance -> instance },
            factory = {
                if (shouldFail) error("factory boom")
                FakeInstance(++nextId, events)
            }
        )

        reactive.onEnable()
        runCurrent()
        assertNull(reactive.activeState.value)
        assertEquals(1, logger.errors.size)

        shouldFail = false
        enabledFlow.value = false
        runCurrent()
        enabledFlow.value = true
        runCurrent()

        assertEquals(1, reactive.activeState.value?.id)
        assertContentEquals(listOf("enable:1"), events)
    }

    @Test
    fun GIVEN_on_enable_failure_WHEN_activated_THEN_active_state_null_and_recovers_on_next_true() = runTest {
        val events = mutableListOf<String>()
        val logger = FakeLogger()
        val enabledFlow = MutableStateFlow(true)
        var shouldFail = true
        var nextId = 0
        val reactive = ReactiveLifecycle(
            enabledFlow = enabledFlow,
            scope = backgroundScope,
            logger = logger,
            lifecycleSelector = { instance -> instance },
            factory = { FakeInstance(++nextId, events, failOnEnable = shouldFail) }
        )

        reactive.onEnable()
        runCurrent()
        assertNull(reactive.activeState.value)
        assertEquals(1, logger.errors.size)

        shouldFail = false
        enabledFlow.value = false
        runCurrent()
        enabledFlow.value = true
        runCurrent()

        assertEquals(2, reactive.activeState.value?.id)
        assertContentEquals(listOf("enable:1", "enable:2"), events)
    }

    @Test
    fun GIVEN_running_lifecycle_WHEN_rapid_disable_and_reenable_THEN_new_epoch_stays_active_without_split_brain() =
        runTest {
            val events = mutableListOf<String>()
            val enabledFlow = MutableStateFlow(true)
            var nextId = 0
            lateinit var reactive: ReactiveLifecycle<Lifecycle>
            reactive = ReactiveLifecycle(
                enabledFlow = enabledFlow,
                scope = backgroundScope,
                lifecycleSelector = { instance -> instance },
                factory = {
                    val id = ++nextId
                    object : Lifecycle {
                        override fun onEnable() {
                            events.add("enable:$id")
                            if (id == 1) {
                                reactive.onDisable()
                                reactive.onEnable()
                            }
                        }

                        override fun onDisable() {
                            events.add("disable:$id")
                        }
                    }
                }
            )

            reactive.onEnable()
            runCurrent()

            assertEquals(2, nextId)
            assertContentEquals(listOf("enable:1", "disable:1", "enable:2"), events)

            enabledFlow.value = false
            runCurrent()
            assertNull(reactive.activeState.value)
            assertContentEquals(listOf("enable:1", "disable:1", "enable:2", "disable:2"), events)

            enabledFlow.value = true
            runCurrent()
            assertEquals(3, nextId)
            assertContentEquals(listOf("enable:1", "disable:1", "enable:2", "disable:2", "enable:3"), events)
        }

    @Test
    fun GIVEN_active_state_collector_WHEN_lifecycle_transitions_THEN_emits_distinct_active_instances() = runTest {
        val events = mutableListOf<String>()
        val enabledFlow = MutableStateFlow(false)
        var nextId = 0
        val reactive = ReactiveLifecycle(
            enabledFlow = enabledFlow,
            scope = backgroundScope,
            lifecycleSelector = { instance -> instance },
            factory = { FakeInstance(++nextId, events) }
        )
        val observedIds = mutableListOf<Int?>()
        backgroundScope.launch {
            reactive.activeState.collect { instance ->
                observedIds.add(instance?.id)
            }
        }
        runCurrent()

        reactive.onEnable()
        runCurrent()
        enabledFlow.value = true
        runCurrent()
        enabledFlow.value = false
        runCurrent()
        enabledFlow.value = true
        runCurrent()
        reactive.onDisable()
        runCurrent()

        assertContentEquals(listOf(null, 1, null, 2, null), observedIds)
    }
}
