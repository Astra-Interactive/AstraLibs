package ru.astrainteractive.astralibs.lifecycle

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import ru.astrainteractive.klibs.mikro.core.coroutines.propagateCancellationException
import ru.astrainteractive.klibs.mikro.core.logging.Logger
import ru.astrainteractive.klibs.mikro.core.logging.StubLogger

/**
 * [Lifecycle] that creates, enables, and disables an instance of [T] reactively as its trigger flow switches
 * on and off.
 */
public class ReactiveLifecycle<T : Any> private constructor(
    private val factoryFlow: Flow<(() -> T)?>,
    private val scope: CoroutineScope,
    private val logger: Logger,
    lifecycleSelector: (T) -> Lifecycle
) : Lifecycle {
    private val lifecycleScope: CoroutineScope = scope.coroutineContext.job
        .let(::SupervisorJob)
        .let(scope.coroutineContext::plus)
        .let(::CoroutineScope)

    private val slot = ReactiveLifecycleSlot(
        controller = SafeLifecycleController(
            lifecycleSelector = lifecycleSelector,
            logger = logger
        )
    )

    /** Currently active instance, or `null` when disabled. */
    public val activeState: StateFlow<T?> = slot.activeState

    public constructor(
        enabledFlow: Flow<Boolean>,
        scope: CoroutineScope,
        logger: Logger = StubLogger,
        lifecycleSelector: (T) -> Lifecycle,
        factory: () -> T
    ) : this(
        factoryFlow = enabledFlow
            .distinctUntilChanged()
            .map { enabled -> if (enabled) factory else null },
        scope = scope,
        logger = logger,
        lifecycleSelector = lifecycleSelector
    )

    override fun onEnable() {
        val epoch = slot.startEpoch() ?: return
        lifecycleScope.launch {
            factoryFlow.collect { factory ->
                if (!slot.isEpochActive(epoch)) {
                    cancel()
                    return@collect
                }
                updateActive(epoch, factory)
            }
        }
    }

    private fun updateActive(epoch: Long, factory: (() -> T)?) {
        slot.deactivate(epoch)
        if (factory == null || !slot.isEpochActive(epoch)) return
        val instance = runCatching(factory)
            .propagateCancellationException()
            .getOrElse { t ->
                logger.error(t) { "#updateActive failed to create instance" }
                return
            }
        slot.activate(epoch, instance)
    }

    override fun onReload() {
        slot.reloadActive()
    }

    override fun onDisable() {
        val active = slot.stop()
        lifecycleScope.coroutineContext.cancelChildren()
        if (active != null) {
            slot.disable(active)
        }
    }

    /**
     * Derives a child [ReactiveLifecycle] active only while this lifecycle has an active parent instance and
     * [enabledFlow] emits `true`. Replacing or disabling the parent disables the previous child instance before
     * creating a new one.
     */
    public fun <R : Any> derive(
        enabledFlow: Flow<Boolean>,
        scope: CoroutineScope = this.scope,
        logger: Logger = this.logger,
        lifecycleSelector: (R) -> Lifecycle,
        factory: (T) -> R
    ): ReactiveLifecycle<R> {
        val derivedFactoryFlow = combine(slot.activeEntryFlow, enabledFlow) { entry, enabled ->
            if (enabled) entry else null
        }
            .distinctUntilChanged { old, new -> old === new }
            .map { entry -> entry?.let { active -> { factory(active.instance) } } }
        return ReactiveLifecycle(
            factoryFlow = derivedFactoryFlow,
            scope = scope,
            logger = logger,
            lifecycleSelector = lifecycleSelector
        )
    }
}
