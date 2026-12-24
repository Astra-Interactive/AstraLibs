@file:Suppress("FunctionNaming")

package ru.astrainteractive.astralibs.event

import be.seeseemelk.mockbukkit.MockBukkit
import be.seeseemelk.mockbukkit.ServerMock
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import org.bukkit.event.HandlerList
import org.bukkit.plugin.Plugin
import org.junit.Rule
import org.junit.rules.Timeout
import ru.astrainteractive.astralibs.coroutines.BukkitMainDispatcher
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicIntegerArray
import kotlin.concurrent.thread
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FlowEventThreadingTest {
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

    private fun runTasks(tasks: ArrayDeque<Runnable>) {
        while (tasks.isNotEmpty()) tasks.removeFirst().run()
    }

    @Test
    fun GIVEN_async_events_fired_from_other_thread_WHEN_tick_runs_THEN_handled_on_primary_thread_in_order() {
        val handled = mutableListOf<Int>()
        val handledOnPrimaryThread = mutableListOf<Boolean>()
        collectFixtures { event ->
            handled += event.number
            handledOnPrimaryThread += server.isPrimaryThread
        }
        thread {
            repeat(ASYNC_EVENT_COUNT) { number ->
                server.pluginManager.callEvent(FixtureEvent(number, isAsync = true))
            }
        }.join()
        assertTrue(handled.isEmpty())
        server.scheduler.performOneTick()
        assertEquals((0 until ASYNC_EVENT_COUNT).toList(), handled)
        assertEquals(List(ASYNC_EVENT_COUNT) { _ -> true }, handledOnPrimaryThread)
    }

    @Test
    fun GIVEN_async_event_waiting_WHEN_main_event_fired_THEN_both_handled_in_order_and_tick_adds_nothing() {
        val handled = mutableListOf<Int>()
        collectFixtures { event ->
            handled += event.number
            event.setCancelled(true)
        }
        thread {
            server.pluginManager.callEvent(FixtureEvent(0, isAsync = true))
        }.join()
        val mainEvent = FixtureEvent(1)
        server.pluginManager.callEvent(mainEvent)
        assertTrue(mainEvent.isCancelled())
        assertEquals(listOf(0, 1), handled)
        server.scheduler.performOneTick()
        assertEquals(listOf(0, 1), handled)
    }

    @Test
    fun GIVEN_collector_on_other_dispatcher_WHEN_events_fired_THEN_handled_there_in_order() {
        val tasks = ArrayDeque<Runnable>()
        val dispatcher = Executor(tasks::addLast).asCoroutineDispatcher()
        val handled = mutableListOf<Int>()
        val job = flowEvent<FixtureEvent>(plugin)
            .filterIsInstance<FixtureEvent>()
            .onEach { event -> handled += event.number }
            .launchIn(scope + dispatcher)
        runTasks(tasks)
        (0 until EVENT_COUNT).forEach { number -> server.pluginManager.callEvent(FixtureEvent(number)) }
        assertTrue(handled.isEmpty())
        runTasks(tasks)
        assertEquals((0 until EVENT_COUNT).toList(), handled)
        server.pluginManager.callEvent(FixtureEvent(EVENT_COUNT))
        runTasks(tasks)
        assertEquals((0..EVENT_COUNT).toList(), handled)
        job.cancel()
        runTasks(tasks)
        assertTrue(FixtureEvent.getHandlerList().registeredListeners.isEmpty())
    }

    @Test
    fun GIVEN_threads_fire_at_once_WHEN_collector_on_other_thread_THEN_every_event_handled_once() {
        val handledCounts = AtomicIntegerArray(EVENT_TOTAL)
        val permits = Semaphore(0)
        val job = scope.launch(
            Dispatchers.Default,
            start = CoroutineStart.UNDISPATCHED
        ) {
            flowEvent<FixtureEvent>(plugin)
                .filterIsInstance<FixtureEvent>()
                .collect { event ->
                    handledCounts.incrementAndGet(event.number)
                    permits.release()
                }
        }
        val registeredListener = FixtureEvent.getHandlerList().registeredListeners.single()
        val executor = Executors.newFixedThreadPool(FIRING_THREAD_COUNT)
        val barrier = CyclicBarrier(FIRING_THREAD_COUNT + 1)
        val firingTasks = (0 until FIRING_THREAD_COUNT).map { threadIndex ->
            executor.submit {
                repeat(ROUND_COUNT) { round ->
                    barrier.await()
                    val number = round * FIRING_THREAD_COUNT + threadIndex
                    registeredListener.callEvent(FixtureEvent(number, isAsync = true))
                }
            }
        }
        try {
            repeat(ROUND_COUNT) { round ->
                barrier.await(ROUND_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                val isRoundHandled = permits.tryAcquire(
                    FIRING_THREAD_COUNT,
                    ROUND_TIMEOUT_SECONDS,
                    TimeUnit.SECONDS
                )
                assertTrue(isRoundHandled, "Round $round: events were not all handled in time")
            }
            firingTasks.forEach { task -> task.get(ROUND_TIMEOUT_SECONDS, TimeUnit.SECONDS) }
            val notHandledOnce = (0 until EVENT_TOTAL).filter { number -> handledCounts.get(number) != 1 }
            assertTrue(notHandledOnce.isEmpty(), "Events not handled exactly once: $notHandledOnce")
            assertFalse(permits.tryAcquire(), "Extra handling beyond the fired events")
        } finally {
            executor.shutdownNow()
            job.cancel()
        }
    }

    @Test
    fun GIVEN_async_event_waiting_WHEN_plugin_disabled_before_tick_THEN_not_handled_and_unregistered() {
        val handledOnThreads = CopyOnWriteArrayList<String>()
        val callerFailures = CopyOnWriteArrayList<Throwable>()
        val job = collectFixtures { event ->
            handledOnThreads += "event ${event.number} on ${Thread.currentThread().name}"
        }
        thread {
            try {
                server.pluginManager.callEvent(FixtureEvent(0, isAsync = true))
            } catch (t: Throwable) {
                callerFailures += t
            }
        }.join()
        assertTrue(callerFailures.isEmpty(), "Caller thread got $callerFailures")
        server.pluginManager.disablePlugin(plugin)
        server.scheduler.performOneTick()
        assertTrue(handledOnThreads.isEmpty(), "Handled after the plugin was disabled: $handledOnThreads")
        job.cancel()
        assertTrue(job.isCompleted)
        assertTrue(FixtureEvent.getHandlerList().registeredListeners.isEmpty())
        assertTrue(handledOnThreads.isEmpty(), "Handled while the job was cancelled: $handledOnThreads")
    }

    companion object {
        private const val EVENT_COUNT = 200
        private const val ASYNC_EVENT_COUNT = 100
        private const val FIRING_THREAD_COUNT = 4
        private const val ROUND_COUNT = 5000
        private const val EVENT_TOTAL = FIRING_THREAD_COUNT * ROUND_COUNT
        private const val ROUND_TIMEOUT_SECONDS = 5L
        private const val TEST_TIMEOUT_SECONDS = 60L
    }
}
