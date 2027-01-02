@file:Suppress("TestFunctionName")

package ru.astrainteractive.astralibs.coroutines

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainCoroutineDispatcher
import kotlinx.coroutines.isActive
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import ru.astrainteractive.klibs.mikro.core.dispatchers.KotlinDispatchers
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DefaultCoroutineScopesTest {
    private class TestMainDispatcher : MainCoroutineDispatcher() {
        override val immediate: MainCoroutineDispatcher
            get() = this

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            Dispatchers.Unconfined.dispatch(context, block)
        }
    }

    private class TrackingDispatchers(
        override val IO: CoroutineDispatcher = Dispatchers.IO,
        override val Default: CoroutineDispatcher = Dispatchers.Default,
        override val Unconfined: CoroutineDispatcher = Dispatchers.Unconfined
    ) : KotlinDispatchers {
        var mainAccessed: Boolean = false
            private set

        override val Main: MainCoroutineDispatcher
            get() {
                mainAccessed = true
                return TestMainDispatcher()
            }
    }

    @Test
    fun GIVEN_non_positive_max_io_parallelism_WHEN_constructed_THEN_throws_illegal_argument() {
        val dispatchers = TrackingDispatchers()

        assertFailsWith<IllegalArgumentException> {
            DefaultCoroutineScopes(dispatchers = dispatchers, maxIoParallelism = 0)
        }
        assertFailsWith<IllegalArgumentException> {
            DefaultCoroutineScopes(dispatchers = dispatchers, maxIoParallelism = -1)
        }
    }

    @Test
    fun GIVEN_new_scopes_WHEN_main_scope_not_read_THEN_main_dispatcher_is_not_accessed() {
        val dispatchers = TrackingDispatchers()
        val scopes = DefaultCoroutineScopes(dispatchers = dispatchers)

        assertFalse(dispatchers.mainAccessed)

        scopes.onDisable()
        assertFalse(dispatchers.mainAccessed)

        assertFalse(scopes.ioScope.isActive)
        assertFalse(scopes.unconfinedScope.isActive)
    }

    @Test
    fun GIVEN_initialized_main_scope_WHEN_on_disable_THEN_all_scopes_cancelled() {
        val dispatchers = TrackingDispatchers()
        val scopes = DefaultCoroutineScopes(dispatchers = dispatchers)

        assertTrue(scopes.mainScope.isActive)
        assertTrue(dispatchers.mainAccessed)

        scopes.onDisable()

        assertFalse(scopes.ioScope.isActive)
        assertFalse(scopes.unconfinedScope.isActive)
        assertFalse(scopes.mainScope.isActive)
    }

    @Test
    fun GIVEN_disabled_scopes_WHEN_main_scope_read_after_on_disable_THEN_returns_cancelled_scope() {
        val dispatchers = TrackingDispatchers()
        val scopes = DefaultCoroutineScopes(dispatchers = dispatchers)

        scopes.onDisable()
        val mainScope = scopes.mainScope

        assertFalse(mainScope.isActive)
    }

    @Test
    fun GIVEN_max_io_parallelism_two_WHEN_launching_concurrent_tasks_THEN_concurrency_is_bounded() = runTest {
        val dispatchers = TrackingDispatchers(IO = Dispatchers.IO)
        val scopes = DefaultCoroutineScopes(dispatchers = dispatchers, maxIoParallelism = 2)
        val active = AtomicInteger(0)
        val maxObserved = AtomicInteger(0)

        try {
            val jobs = List(8) {
                scopes.ioScope.launch {
                    val current = active.incrementAndGet()
                    maxObserved.accumulateAndGet(current, Math::max)
                    try {
                        Thread.sleep(30L)
                    } finally {
                        active.decrementAndGet()
                    }
                }
            }
            jobs.joinAll()
        } finally {
            scopes.onDisable()
        }

        assertTrue(
            maxObserved.get() in 1..2,
            "Expected max concurrent tasks in 1..2, got ${maxObserved.get()}"
        )
    }
}
