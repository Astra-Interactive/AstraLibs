package ru.astrainteractive.astralibs.lifecycle

import ru.astrainteractive.klibs.mikro.core.logging.Logger
import ru.astrainteractive.klibs.mikro.core.logging.StubLogger

/** Wraps this iterable of lifecycles into a [CompositeLifecycle]. */
public fun Iterable<Lifecycle>.asLifecycle(logger: Logger = StubLogger): Lifecycle {
    return CompositeLifecycle(
        children = toList(),
        logger = logger
    )
}

/** Creates a [CompositeLifecycle] from [children] in declaration order. */
public fun compositeLifecycle(vararg children: Lifecycle, logger: Logger = StubLogger): Lifecycle {
    return CompositeLifecycle(
        children = children.toList(),
        logger = logger
    )
}
