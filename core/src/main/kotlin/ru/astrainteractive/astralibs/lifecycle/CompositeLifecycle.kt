package ru.astrainteractive.astralibs.lifecycle

import ru.astrainteractive.klibs.mikro.core.logging.Logger
import ru.astrainteractive.klibs.mikro.core.logging.StubLogger

/**
 * [Lifecycle] that delegates [onEnable] and [onReload] to [children] in order and [onDisable] in reverse order,
 * isolating failures during [onDisable] so every child can clean up.
 */
public class CompositeLifecycle(
    private val children: List<Lifecycle>,
    private val logger: Logger = StubLogger
) : Lifecycle {
    override fun onEnable() {
        children.forEach { child -> child.onEnable() }
    }

    override fun onReload() {
        children.forEach { child -> child.onReload() }
    }

    override fun onDisable() {
        children.asReversed().forEach { child ->
            runCatching { child.onDisable() }
                .onFailure { t -> logger.error(t) { "#onDisable failed for ${child::class.simpleName}" } }
        }
    }
}
