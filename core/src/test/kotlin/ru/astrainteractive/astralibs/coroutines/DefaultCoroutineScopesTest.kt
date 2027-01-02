@file:Suppress("TestFunctionName")

package ru.astrainteractive.astralibs.coroutines

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.runTest
import ru.astrainteractive.astralibs.service.fake.FakeLogger
import ru.astrainteractive.klibs.mikro.core.dispatchers.KotlinDispatchers
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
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
    fun GIVEN_non_positive_max_io_parallelism_WHEN_constructed_THEN_logs_warning_and_falls_back() {
        val dispatchers = TrackingDispatchers()
        val zeroLogger = FakeLogger()
        val negativeLogger = FakeLogger()

        val zeroScopes = DefaultCoroutineScopes(
            dispatchers = dispatchers,
            logger = zeroLogger,
            maxIoParallelism = 0
        )
        val negativeScopes = DefaultCoroutineScopes(
            dispatchers = dispatchers,
            logger = negativeLogger,
            maxIoParallelism = -1
        )
        try {
            assertTrue(zeroScopes.ioScope.isActive)
            assertTrue(negativeScopes.ioScope.isActive)
            assertEquals(1, zeroLogger.warnings.size)
            assertEquals(1, negativeLogger.warnings.size)
        } finally {
            zeroScopes.onDisable()
            negativeScopes.onDisable()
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
    fun GIVEN_disabled_scopes_WHEN_main_scope_read_repeatedly_after_on_disable_THEN_stays_cancelled() {
        val dispatchers = TrackingDispatchers()
        val scopes = DefaultCoroutineScopes(dispatchers = dispatchers)

        scopes.onDisable()
        val firstMain = scopes.mainScope
        val secondMain = scopes.mainScope

        assertFalse(firstMain.isActive)
        assertFalse(secondMain.isActive)
        assertSame(firstMain, secondMain)
    }

    @Test
    fun GIVEN_active_scopes_WHEN_on_disable_called_twice_THEN_is_idempotent_and_cancelled() {
        val dispatchers = TrackingDispatchers()
        val scopes = DefaultCoroutineScopes(dispatchers = dispatchers)
        assertTrue(scopes.mainScope.isActive)

        scopes.onDisable()
        scopes.onDisable()

        assertFalse(scopes.ioScope.isActive)
        assertFalse(scopes.unconfinedScope.isActive)
        assertFalse(scopes.mainScope.isActive)
    }

    @Test
    fun GIVEN_active_scopes_WHEN_io_scope_cancelled_THEN_sibling_scopes_stay_active() {
        val dispatchers = TrackingDispatchers()
        val scopes = DefaultCoroutineScopes(dispatchers = dispatchers)
        try {
            assertTrue(scopes.mainScope.isActive)
            assertTrue(scopes.unconfinedScope.isActive)

            scopes.ioScope.cancel()

            assertFalse(scopes.ioScope.isActive)
            assertTrue(scopes.unconfinedScope.isActive)
            assertTrue(scopes.mainScope.isActive)
        } finally {
            scopes.onDisable()
        }
    }

    @Test
    fun GIVEN_max_io_parallelism_two_WHEN_launching_concurrent_tasks_THEN_concurrency_is_bounded() = runTest {
        val dispatchers = TrackingDispatchers(IO = Dispatchers.IO)
        val scopes = DefaultCoroutineScopes(dispatchers = dispatchers, maxIoParallelism = 2)
        val mutex = Mutex()
        var active = 0
        var maxObserved = 0

        try {
            val jobs = List(8) {
                scopes.ioScope.launch {
                    mutex.withLock {
                        active += 1
                        if (active > maxObserved) {
                            maxObserved = active
                        }
                    }
                    try {
                        Thread.sleep(30L)
                    } finally {
                        mutex.withLock {
                            active -= 1
                        }
                    }
                }
            }
            jobs.joinAll()
        } finally {
            scopes.onDisable()
        }

        assertTrue(
            maxObserved in 1..2,
            "Expected max concurrent tasks in 1..2, got $maxObserved"
        )
    }
}
