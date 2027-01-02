package ru.astrainteractive.astralibs.coroutines

import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import ru.astrainteractive.astralibs.lifecycle.Lifecycle
import ru.astrainteractive.klibs.mikro.core.dispatchers.KotlinDispatchers
import ru.astrainteractive.klibs.mikro.core.logging.Logger
import ru.astrainteractive.klibs.mikro.core.logging.StubLogger
import java.util.concurrent.atomic.AtomicBoolean

/** Lifecycle-bound coroutine scopes for IO, main-thread, and unconfined work. */
public interface CoroutineScopes : Lifecycle {
    public val ioScope: CoroutineScope
    public val mainScope: CoroutineScope
    public val unconfinedScope: CoroutineScope
}

/**
 * [CoroutineScopes] backed by [KotlinDispatchers] with bounded IO parallelism and lazy [mainScope] creation.
 *
 * @param maxIoParallelism upper bound on concurrent coroutines on [ioScope]; must be positive
 * @throws IllegalArgumentException if [maxIoParallelism] is not positive
 */
public class DefaultCoroutineScopes(
    private val dispatchers: KotlinDispatchers,
    private val logger: Logger = StubLogger,
    private val maxIoParallelism: Int = DEFAULT_MAX_IO_PARALLELISM
) : CoroutineScopes {
    init {
        require(maxIoParallelism > 0) { "maxIoParallelism must be positive, got $maxIoParallelism" }
    }

    private val isDisabled = AtomicBoolean(false)

    private val exceptionHandler: CoroutineExceptionHandler = CoroutineExceptionHandler { _, t ->
        logger.error(t) { "#DefaultCoroutineScopes uncaught coroutine exception" }
    }

    private val mainScopeLazy: Lazy<CoroutineScope> = lazy {
        val scope = CoroutineScope(
            dispatchers.Main + SupervisorJob() + exceptionHandler + CoroutineTimings()
        )
        if (isDisabled.get()) {
            scope.cancel()
        }
        scope
    }

    override val ioScope: CoroutineScope = CoroutineScope(
        dispatchers.IO.limitedParallelism(maxIoParallelism) +
            SupervisorJob() +
            exceptionHandler +
            CoroutineTimings()
    )

    override val mainScope: CoroutineScope
        get() {
            val scope = mainScopeLazy.value
            if (isDisabled.get()) {
                scope.cancel()
            }
            return scope
        }

    override val unconfinedScope: CoroutineScope = CoroutineScope(
        dispatchers.Unconfined + SupervisorJob() + exceptionHandler + CoroutineTimings()
    )

    override fun onDisable() {
        isDisabled.set(true)
        unconfinedScope.cancel()
        if (mainScopeLazy.isInitialized()) {
            mainScopeLazy.value.cancel()
        }
        ioScope.cancel()
    }

    public companion object {
        public const val DEFAULT_MAX_IO_PARALLELISM: Int = 4
    }
}
