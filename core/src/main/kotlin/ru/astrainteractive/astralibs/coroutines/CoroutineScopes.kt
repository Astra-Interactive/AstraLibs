package ru.astrainteractive.astralibs.coroutines

import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import ru.astrainteractive.astralibs.lifecycle.Lifecycle
import ru.astrainteractive.klibs.mikro.core.dispatchers.KotlinDispatchers
import ru.astrainteractive.klibs.mikro.core.logging.Logger
import ru.astrainteractive.klibs.mikro.core.logging.StubLogger

/** Lifecycle-bound coroutine scopes for IO, main-thread, and unconfined work. */
public interface CoroutineScopes : Lifecycle {
    public val ioScope: CoroutineScope
    public val mainScope: CoroutineScope
    public val unconfinedScope: CoroutineScope
}

/**
 * [CoroutineScopes] backed by [KotlinDispatchers] with bounded IO parallelism and lazy [mainScope] creation.
 *
 * @param maxIoParallelism upper bound on concurrent coroutines on [ioScope]; non-positive values log a warning and
 * fall back to [DEFAULT_MAX_IO_PARALLELISM]
 */
public class DefaultCoroutineScopes(
    private val dispatchers: KotlinDispatchers,
    private val logger: Logger = StubLogger,
    private val maxIoParallelism: Int = DEFAULT_MAX_IO_PARALLELISM
) : CoroutineScopes {
    private val supervisorJob = SupervisorJob()

    private val effectiveIoParallelism: Int = if (maxIoParallelism > 0) {
        maxIoParallelism
    } else {
        logger.warn {
            "#DefaultCoroutineScopes invalid maxIoParallelism=$maxIoParallelism, "
                .plus("falling back to $DEFAULT_MAX_IO_PARALLELISM")
        }
        DEFAULT_MAX_IO_PARALLELISM
    }

    private val exceptionHandler: CoroutineExceptionHandler = CoroutineExceptionHandler { _, t ->
        logger.error(t) { "#DefaultCoroutineScopes uncaught coroutine exception" }
    }

    private val mainScopeLazy: Lazy<CoroutineScope> = lazy {
        dispatchers.Main
            .plus(SupervisorJob(supervisorJob))
            .plus(exceptionHandler)
            .plus(CoroutineTimings())
            .let(::CoroutineScope)
    }

    override val ioScope: CoroutineScope = dispatchers.IO.limitedParallelism(effectiveIoParallelism)
        .plus(SupervisorJob(supervisorJob))
        .plus(exceptionHandler)
        .plus(CoroutineTimings())
        .let(::CoroutineScope)

    override val mainScope: CoroutineScope
        get() = mainScopeLazy.value

    override val unconfinedScope: CoroutineScope = dispatchers.Unconfined
        .plus(SupervisorJob(supervisorJob))
        .plus(exceptionHandler)
        .plus(CoroutineTimings())
        .let(::CoroutineScope)

    override fun onDisable() {
        supervisorJob.cancel()
    }

    public companion object {
        public const val DEFAULT_MAX_IO_PARALLELISM: Int = 4
    }
}
