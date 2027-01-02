package ru.astrainteractive.astralibs.lifecycle

import ru.astrainteractive.klibs.mikro.core.coroutines.propagateCancellationException
import ru.astrainteractive.klibs.mikro.core.logging.Logger

internal class SafeLifecycleController<T : Any>(
    private val lifecycleSelector: (T) -> Lifecycle,
    private val logger: Logger
) {
    fun create(factory: () -> T): T? {
        return runCatching { factory() }
            .propagateCancellationException()
            .getOrElse { t ->
                logger.error(t) { "#create failed to create instance" }
                null
            }
    }

    fun enable(instance: T): Boolean {
        return runCatching { lifecycleSelector(instance).onEnable() }
            .propagateCancellationException()
            .fold(
                onSuccess = { true },
                onFailure = { t ->
                    logger.error(t) { "#enable failed to enable ${instance::class.simpleName}" }
                    false
                }
            )
    }

    fun reload(instance: T) {
        lifecycleSelector(instance).onReload()
    }

    fun disable(instance: T) {
        runCatching { lifecycleSelector(instance).onDisable() }
            .propagateCancellationException()
            .onFailure { t ->
                logger.error(t) { "#disable failed to disable ${instance::class.simpleName}" }
            }
    }
}
