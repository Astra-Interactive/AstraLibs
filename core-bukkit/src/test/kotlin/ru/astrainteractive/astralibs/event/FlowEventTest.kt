@file:Suppress("FunctionNaming")

package ru.astrainteractive.astralibs.event

import be.seeseemelk.mockbukkit.MockBukkit
import be.seeseemelk.mockbukkit.ServerMock
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.launch
import org.bukkit.event.EventPriority
import org.bukkit.event.HandlerList
import org.bukkit.plugin.Plugin
import org.junit.Rule
import org.junit.rules.Timeout
import ru.astrainteractive.astralibs.coroutines.BukkitMainDispatcher
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class FlowEventTest {
    @get:Rule
    val timeout: Timeout = Timeout.seconds(TEST_TIMEOUT_SECONDS)
    private val failures = CopyOnWriteArrayList<Throwable>()
    private lateinit var server: ServerMock
    private lateinit var plugin: Plugin
    private lateinit var scope: CoroutineScope

    @BeforeTest
    fun setup() {
        server = MockBukkit.mock()
        plugin = MockBukkit.createMockPlugin()
        val exceptionHandler = CoroutineExceptionHandler { _, t -> failures += t }
        scope = CoroutineScope(SupervisorJob() + BukkitMainDispatcher(plugin) + exceptionHandler)
    }

    @AfterTest
    fun tearDown() {
        scope.cancel()
        HandlerList.unregisterAll()
        MockBukkit.unmock()
        assertTrue(failures.isEmpty(), "Unexpected failures: $failures")
    }

    private fun collectFixtures(onEvent: suspend (FixtureEvent) -> Unit): Job {
        return flowEvent<FixtureEvent>(plugin)
            .filterIsInstance<FixtureEvent>()
            .onEach(onEvent)
            .launchIn(scope)
    }

    private fun assertPublicStaticReturningFlow(method: Method) {
        assertTrue(Modifier.isPublic(method.modifiers), "$method is not public")
        assertTrue(Modifier.isStatic(method.modifiers), "$method is not static")
        assertEquals(
            Flow::class.java,
            method.returnType,
            "$method does not return Flow"
        )
    }

    @Test
    fun GIVEN_event_fired_in_launch_on_main_dispatcher_WHEN_collector_cancels_it_THEN_cancelled_in_time() {
        var isCancelledAfterCall = false
        collectFixtures { event -> event.setCancelled(true) }
        val event = FixtureEvent(0)
        scope.launch {
            server.pluginManager.callEvent(event)
            isCancelledAfterCall = event.isCancelled()
        }
        assertTrue(isCancelledAfterCall)
    }

    @Test
    fun GIVEN_event_fired_in_collector_of_outer_event_WHEN_collected_THEN_cancelled_in_time() {
        var isCancelledAfterCall = false
        collectFixtures { event -> event.setCancelled(true) }
        flowEvent<FixtureOuterEvent>(plugin)
            .filterIsInstance<FixtureOuterEvent>()
            .onEach { _ ->
                val innerEvent = FixtureEvent(0)
                server.pluginManager.callEvent(innerEvent)
                isCancelledAfterCall = innerEvent.isCancelled()
            }
            .launchIn(scope)
        server.pluginManager.callEvent(FixtureOuterEvent())
        assertTrue(isCancelledAfterCall)
    }

    @Test
    fun GIVEN_event_fired_in_collector_of_outer_event_through_transform_WHEN_collected_THEN_cancelled_in_time() {
        var isCancelledAfterCall = false
        flowEvent<FixtureEvent>(plugin)
            .filterIsInstance<FixtureEvent>()
            .transform { event -> emit(event) }
            .onEach { event -> event.setCancelled(true) }
            .launchIn(scope)
        flowEvent<FixtureOuterEvent>(plugin)
            .filterIsInstance<FixtureOuterEvent>()
            .onEach { _ ->
                val innerEvent = FixtureEvent(0)
                server.pluginManager.callEvent(innerEvent)
                isCancelledAfterCall = innerEvent.isCancelled()
            }
            .launchIn(scope)
        server.pluginManager.callEvent(FixtureOuterEvent())
        assertTrue(isCancelledAfterCall)
    }

    @Test
    fun GIVEN_event_fired_in_collector_of_outer_event_through_flow_builder_WHEN_collected_THEN_cancelled_in_time() {
        var isCancelledAfterCall = false
        val source = flowEvent<FixtureEvent>(plugin).filterIsInstance<FixtureEvent>()
        flow { source.collect { event -> emit(event) } }
            .onEach { event -> event.setCancelled(true) }
            .launchIn(scope)
        flowEvent<FixtureOuterEvent>(plugin)
            .filterIsInstance<FixtureOuterEvent>()
            .onEach { _ ->
                val innerEvent = FixtureEvent(0)
                server.pluginManager.callEvent(innerEvent)
                isCancelledAfterCall = innerEvent.isCancelled()
            }
            .launchIn(scope)
        server.pluginManager.callEvent(FixtureOuterEvent())
        assertTrue(isCancelledAfterCall)
    }

    @Test
    fun GIVEN_flows_fire_into_each_other_WHEN_outer_fired_THEN_inner_cancelled_in_time_and_outer_handled_twice() {
        var outerHandledCount = 0
        var isCancelledAfterCall = false
        flowEvent<FixtureEvent>(plugin)
            .filterIsInstance<FixtureEvent>()
            .onEach { event ->
                event.setCancelled(true)
                server.pluginManager.callEvent(FixtureOuterEvent())
            }
            .launchIn(scope)
        flowEvent<FixtureOuterEvent>(plugin)
            .filterIsInstance<FixtureOuterEvent>()
            .onEach { _ ->
                outerHandledCount += 1
                if (outerHandledCount == 1) {
                    val innerEvent = FixtureEvent(0)
                    server.pluginManager.callEvent(innerEvent)
                    isCancelledAfterCall = innerEvent.isCancelled()
                }
            }
            .launchIn(scope)
        server.pluginManager.callEvent(FixtureOuterEvent())
        assertTrue(isCancelledAfterCall)
        assertEquals(2, outerHandledCount)
    }

    @Test
    fun GIVEN_handler_fires_200_events_WHEN_collected_THEN_none_cancelled_at_return_and_handled_in_order() {
        val handled = mutableListOf<Int>()
        val cancelledAfterCall = mutableListOf<Boolean>()
        var handledAtLoopEnd = emptyList<Int>()
        collectFixtures { event ->
            handled += event.number
            event.setCancelled(true)
            if (event.number == 0) {
                (1..NESTED_EVENT_COUNT).forEach { number ->
                    val nestedEvent = FixtureEvent(number)
                    server.pluginManager.callEvent(nestedEvent)
                    cancelledAfterCall += nestedEvent.isCancelled()
                }
                handledAtLoopEnd = handled.toList()
            }
        }
        server.pluginManager.callEvent(FixtureEvent(0))
        assertEquals(NESTED_EVENT_COUNT, cancelledAfterCall.size)
        assertFalse(cancelledAfterCall.any { isCancelled -> isCancelled })
        assertEquals(listOf(0), handledAtLoopEnd)
        assertEquals((0..NESTED_EVENT_COUNT).toList(), handled)
    }

    @Test
    fun GIVEN_collector_suspended_on_first_event_WHEN_200_events_fired_THEN_call_returns_and_all_handled_in_order() {
        val gate = CompletableDeferred<Unit>()
        val handled = mutableListOf<Int>()
        collectFixtures { event ->
            handled += event.number
            if (event.number == 0) gate.await()
        }
        server.pluginManager.callEvent(FixtureEvent(0))
        (1..EVENT_COUNT).forEach { number -> server.pluginManager.callEvent(FixtureEvent(number)) }
        assertEquals(listOf(0), handled)
        gate.complete(Unit)
        assertEquals((0..EVENT_COUNT).toList(), handled)
    }

    @Test
    fun GIVEN_handler_fires_event_then_suspends_WHEN_completed_and_next_event_fired_THEN_next_event_handled() {
        val gate = CompletableDeferred<Unit>()
        val handled = mutableListOf<Int>()
        collectFixtures { event ->
            handled += event.number
            if (event.number == 0) {
                server.pluginManager.callEvent(FixtureEvent(1))
                gate.await()
            }
        }
        server.pluginManager.callEvent(FixtureEvent(0))
        assertEquals(listOf(0), handled)
        gate.complete(Unit)
        assertEquals(listOf(0, 1), handled)
        server.pluginManager.callEvent(FixtureEvent(2))
        assertEquals(listOf(0, 1, 2), handled)
    }

    @Test
    fun GIVEN_child_event_WHEN_collected_without_subclasses_THEN_child_is_not_received() {
        val handled = mutableListOf<Int>()
        collectFixtures { event -> handled += event.number }
        server.pluginManager.callEvent(FixtureChildEvent(0))
        assertTrue(handled.isEmpty())
    }

    @Test
    fun GIVEN_child_event_WHEN_collected_with_subclasses_THEN_child_is_received() {
        val handled = mutableListOf<Int>()
        flowEvent<FixtureEvent>(plugin, includeSubclasses = true)
            .filterIsInstance<FixtureEvent>()
            .onEach { event -> handled += event.number }
            .launchIn(scope)
        server.pluginManager.callEvent(FixtureChildEvent(0))
        assertEquals(listOf(0), handled)
    }

    @Test
    fun GIVEN_child_requested_with_subclasses_WHEN_plain_event_fired_THEN_plain_event_is_not_received() {
        val handled = mutableListOf<Int>()
        flowEvent<FixtureChildEvent>(plugin, includeSubclasses = true)
            .filterIsInstance<FixtureChildEvent>()
            .onEach { event -> handled += event.number }
            .launchIn(scope)
        server.pluginManager.callEvent(FixtureEvent(0))
        assertTrue(handled.isEmpty())
        server.pluginManager.callEvent(FixtureChildEvent(1))
        assertEquals(listOf(1), handled)
    }

    @Test
    fun GIVEN_cancelled_event_WHEN_ignore_cancelled_THEN_only_not_cancelled_event_is_received() {
        val handled = mutableListOf<Int>()
        flowEvent<FixtureEvent>(plugin, ignoreCancelled = true)
            .filterIsInstance<FixtureEvent>()
            .onEach { event -> handled += event.number }
            .launchIn(scope)
        server.pluginManager.callEvent(FixtureEvent(0).apply { setCancelled(true) })
        server.pluginManager.callEvent(FixtureEvent(1))
        assertEquals(listOf(1), handled)
    }

    @Test
    fun GIVEN_cancelled_event_WHEN_default_THEN_both_events_are_received() {
        val handled = mutableListOf<Int>()
        collectFixtures { event -> handled += event.number }
        server.pluginManager.callEvent(FixtureEvent(0).apply { setCancelled(true) })
        server.pluginManager.callEvent(FixtureEvent(1))
        assertEquals(listOf(0, 1), handled)
    }

    @Test
    fun GIVEN_take_one_WHEN_first_event_fired_THEN_listener_removed_and_later_events_not_handled() {
        val handled = mutableListOf<Int>()
        val job = flowEvent<FixtureEvent>(plugin)
            .filterIsInstance<FixtureEvent>()
            .take(1)
            .onEach { event -> handled += event.number }
            .launchIn(scope)
        server.pluginManager.callEvent(FixtureEvent(0))
        assertTrue(FixtureEvent.getHandlerList().registeredListeners.isEmpty())
        assertTrue(job.isCompleted)
        server.pluginManager.callEvent(FixtureEvent(1))
        assertEquals(listOf(0), handled)
    }

    @Test
    fun GIVEN_take_one_WHEN_first_event_fired_in_launch_THEN_listener_removed_right_after_call() {
        val handled = mutableListOf<Int>()
        flowEvent<FixtureEvent>(plugin)
            .filterIsInstance<FixtureEvent>()
            .take(1)
            .onEach { event -> handled += event.number }
            .launchIn(scope)
        var listenerCountAfterCall = -1
        scope.launch {
            server.pluginManager.callEvent(FixtureEvent(0))
            listenerCountAfterCall = FixtureEvent.getHandlerList().registeredListeners.size
        }
        assertEquals(0, listenerCountAfterCall)
        assertEquals(listOf(0), handled)
    }

    @Test
    fun GIVEN_take_two_WHEN_handler_fires_two_more_THEN_only_first_two_handled_and_unregistered() {
        val handled = mutableListOf<Int>()
        val job = flowEvent<FixtureEvent>(plugin)
            .filterIsInstance<FixtureEvent>()
            .take(2)
            .onEach { event ->
                handled += event.number
                if (event.number == 0) {
                    server.pluginManager.callEvent(FixtureEvent(1))
                    server.pluginManager.callEvent(FixtureEvent(2))
                    server.pluginManager.callEvent(FixtureEvent(3))
                }
            }
            .launchIn(scope)
        server.pluginManager.callEvent(FixtureEvent(0))
        assertEquals(listOf(0, 1), handled)
        assertTrue(FixtureEvent.getHandlerList().registeredListeners.isEmpty())
        assertTrue(job.isCompleted)
    }

    @Test
    fun GIVEN_collection_cancelled_WHEN_event_fired_THEN_listener_removed_and_event_not_handled() {
        val handled = mutableListOf<Int>()
        val job = collectFixtures { event -> handled += event.number }
        assertTrue(FixtureEvent.getHandlerList().registeredListeners.isNotEmpty())
        job.cancel()
        assertTrue(FixtureEvent.getHandlerList().registeredListeners.isEmpty())
        server.pluginManager.callEvent(FixtureEvent(0))
        assertTrue(handled.isEmpty())
    }

    @Test
    fun GIVEN_collection_cancelled_in_launch_WHEN_event_fired_after_cancel_THEN_not_handled_and_unregistered() {
        val handled = mutableListOf<Int>()
        val job = collectFixtures { event -> handled += event.number }
        scope.launch {
            job.cancel()
            server.pluginManager.callEvent(FixtureEvent(0))
        }
        assertTrue(handled.isEmpty())
        assertTrue(FixtureEvent.getHandlerList().registeredListeners.isEmpty())
    }

    @Test
    fun GIVEN_handler_throws_WHEN_event_fired_THEN_call_returns_listener_removed_and_exception_reported() {
        val handled = mutableListOf<Int>()
        collectFixtures { event ->
            handled += event.number
            throw IllegalStateException(ERROR_MESSAGE)
        }
        server.pluginManager.callEvent(FixtureEvent(0))
        server.pluginManager.callEvent(FixtureEvent(1))
        assertEquals(listOf(0), handled)
        assertTrue(FixtureEvent.getHandlerList().registeredListeners.isEmpty())
        val failure = assertIs<IllegalStateException>(failures.single())
        assertEquals(ERROR_MESSAGE, failure.message)
        failures.clear()
    }

    @Test
    fun GIVEN_flow_not_collected_WHEN_created_THEN_listener_not_registered() {
        flowEvent<FixtureEvent>(plugin)
        assertTrue(FixtureEvent.getHandlerList().registeredListeners.isEmpty())
    }

    @Test
    fun GIVEN_buffered_flow_suspended_on_first_event_WHEN_200_events_fired_THEN_all_handled_in_order() {
        val gate = CompletableDeferred<Unit>()
        val handled = mutableListOf<Int>()
        flowEvent<FixtureEvent>(plugin)
            .buffer(Channel.UNLIMITED)
            .filterIsInstance<FixtureEvent>()
            .onEach { event ->
                handled += event.number
                if (event.number == 0) gate.await()
            }
            .launchIn(scope)
        (0 until EVENT_COUNT).forEach { number -> server.pluginManager.callEvent(FixtureEvent(number)) }
        assertEquals(listOf(0), handled)
        gate.complete(Unit)
        assertEquals((0 until EVENT_COUNT).toList(), handled)
    }

    @Test
    fun GIVEN_transform_operator_WHEN_event_fired_in_launch_THEN_cancelled_in_time() {
        var isCancelledAfterCall = false
        flowEvent<FixtureEvent>(plugin)
            .transform { event -> emit(event) }
            .filterIsInstance<FixtureEvent>()
            .onEach { event -> event.setCancelled(true) }
            .launchIn(scope)
        val event = FixtureEvent(0)
        scope.launch {
            server.pluginManager.callEvent(event)
            isCancelledAfterCall = event.isCancelled()
        }
        assertTrue(isCancelledAfterCall)
    }

    @Test
    fun GIVEN_take_handler_fires_event_then_suspends_WHEN_resumed_and_next_event_fired_THEN_next_event_handled() {
        val gate = CompletableDeferred<Unit>()
        val handled = mutableListOf<Int>()
        flowEvent<FixtureEvent>(plugin)
            .filterIsInstance<FixtureEvent>()
            .take(TAKE_COUNT)
            .onEach { event ->
                handled += event.number
                if (event.number == 0) {
                    server.pluginManager.callEvent(FixtureEvent(1))
                    gate.await()
                }
            }
            .launchIn(scope)
        server.pluginManager.callEvent(FixtureEvent(0))
        assertEquals(listOf(0), handled)
        gate.complete(Unit)
        assertEquals(listOf(0, 1), handled)
        server.pluginManager.callEvent(FixtureEvent(2))
        assertEquals(listOf(0, 1, 2), handled)
    }

    @Test
    fun GIVEN_transform_handler_fires_event_then_suspends_WHEN_resumed_and_next_event_fired_THEN_next_event_handled() {
        val gate = CompletableDeferred<Unit>()
        val handled = mutableListOf<Int>()
        flowEvent<FixtureEvent>(plugin)
            .filterIsInstance<FixtureEvent>()
            .transform { event -> emit(event) }
            .onEach { event ->
                handled += event.number
                if (event.number == 0) {
                    server.pluginManager.callEvent(FixtureEvent(1))
                    gate.await()
                }
            }
            .launchIn(scope)
        server.pluginManager.callEvent(FixtureEvent(0))
        assertEquals(listOf(0), handled)
        gate.complete(Unit)
        assertEquals(listOf(0, 1), handled)
        server.pluginManager.callEvent(FixtureEvent(2))
        assertEquals(listOf(0, 1, 2), handled)
    }

    @Test
    fun GIVEN_flow_handler_fires_event_then_suspends_WHEN_resumed_and_next_event_fired_THEN_next_event_handled() {
        val gate = CompletableDeferred<Unit>()
        val handled = mutableListOf<Int>()
        val source = flowEvent<FixtureEvent>(plugin).filterIsInstance<FixtureEvent>()
        flow { source.collect { event -> emit(event) } }
            .onEach { event ->
                handled += event.number
                if (event.number == 0) {
                    server.pluginManager.callEvent(FixtureEvent(1))
                    gate.await()
                }
            }
            .launchIn(scope)
        server.pluginManager.callEvent(FixtureEvent(0))
        assertEquals(listOf(0), handled)
        gate.complete(Unit)
        assertEquals(listOf(0, 1), handled)
        server.pluginManager.callEvent(FixtureEvent(2))
        assertEquals(listOf(0, 1, 2), handled)
    }

    @Test
    fun GIVEN_reified_flow_with_positional_priority_WHEN_event_fired_THEN_event_received() {
        val handled = mutableListOf<Int>()
        flowEvent<FixtureEvent>(plugin, EventPriority.MONITOR)
            .filterIsInstance<FixtureEvent>()
            .onEach { event -> handled += event.number }
            .launchIn(scope)
        server.pluginManager.callEvent(FixtureEvent(0))
        assertEquals(listOf(0), handled)
    }

    @Test
    fun GIVEN_class_flow_with_positional_priority_WHEN_event_fired_THEN_event_received() {
        val handled = mutableListOf<Int>()
        flowEvent(plugin, FixtureEvent::class.java, EventPriority.MONITOR)
            .filterIsInstance<FixtureEvent>()
            .onEach { event -> handled += event.number }
            .launchIn(scope)
        server.pluginManager.callEvent(FixtureEvent(0))
        assertEquals(listOf(0), handled)
    }

    @Test
    fun GIVEN_code_compiled_against_old_version_WHEN_linked_THEN_old_signatures_exist() {
        val fileClass = Class.forName(FLOW_EVENT_FILE_CLASS)
        val oldSignature = fileClass.getMethod(
            FLOW_EVENT_METHOD,
            Plugin::class.java,
            Class::class.java,
            EventPriority::class.java
        )
        val defaultsSignature = fileClass.getMethod(
            FLOW_EVENT_DEFAULTS_METHOD,
            Plugin::class.java,
            Class::class.java,
            EventPriority::class.java,
            Int::class.javaPrimitiveType,
            Any::class.java
        )
        assertPublicStaticReturningFlow(oldSignature)
        assertPublicStaticReturningFlow(defaultsSignature)
        val eventFlow = assertIs<Flow<*>>(
            defaultsSignature.invoke(
                null,
                plugin,
                FixtureEvent::class.java,
                null,
                EVENT_PRIORITY_DEFAULT_MASK,
                null
            )
        )
        val handled = mutableListOf<Int>()
        eventFlow
            .filterIsInstance<FixtureEvent>()
            .onEach { event -> handled += event.number }
            .launchIn(scope)
        server.pluginManager.callEvent(FixtureEvent(0))
        assertEquals(listOf(0), handled)
    }

    companion object {
        private const val EVENT_COUNT = 200
        private const val NESTED_EVENT_COUNT = 200
        private const val TAKE_COUNT = 10
        private const val ERROR_MESSAGE = "handler failed"
        private const val TEST_TIMEOUT_SECONDS = 60L
        private const val FLOW_EVENT_FILE_CLASS = "ru.astrainteractive.astralibs.event.FlowEventKt"
        private const val FLOW_EVENT_METHOD = "flowEvent"
        private const val FLOW_EVENT_DEFAULTS_METHOD = "flowEvent\$default"
        private const val EVENT_PRIORITY_DEFAULT_MASK = 4
    }
}
