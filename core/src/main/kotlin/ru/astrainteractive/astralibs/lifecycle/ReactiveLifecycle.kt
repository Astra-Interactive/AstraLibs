package ru.astrainteractive.astralibs.lifecycle

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalForInheritanceCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.getAndUpdate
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
    private val triggerFlow: Flow<Any?>,
    private val scope: CoroutineScope,
    private val logger: Logger,
    private val lifecycleSelector: (T) -> Lifecycle,
    private val instanceFactory: (Any) -> T
) : Lifecycle {
    private val lifecycleScope: CoroutineScope = scope.coroutineContext.job
        .let(::SupervisorJob)
        .let(scope.coroutineContext::plus)
        .let(::CoroutineScope)

    private val stateFlow = MutableStateFlow(
        LifecycleState<T>(
            isRunning = false,
            epoch = 0L,
            active = null
        )
    )

    /** Currently active instance, or `null` when disabled. */
    @OptIn(ExperimentalForInheritanceCoroutinesApi::class)
    public val activeState: StateFlow<T?> = object : StateFlow<T?> {
        override val value: T?
            get() = stateFlow.value.active?.instance

        override val replayCache: List<T?>
            get() = listOf(value)

        override suspend fun collect(collector: FlowCollector<T?>): Nothing {
            var hasEmitted = false
            var lastValue: T? = null
            stateFlow.collect { current ->
                val mapped = current.active?.instance
                if (!hasEmitted || mapped != lastValue) {
                    hasEmitted = true
                    lastValue = mapped
                    collector.emit(mapped)
                }
            }
        }
    }

    public constructor(
        enabledFlow: Flow<Boolean>,
        scope: CoroutineScope,
        logger: Logger = StubLogger,
        lifecycleSelector: (T) -> Lifecycle,
        factory: () -> T
    ) : this(
        triggerFlow = enabledFlow.map { enabled -> if (enabled) Unit else null },
        scope = scope,
        logger = logger,
        lifecycleSelector = lifecycleSelector,
        instanceFactory = { _ -> factory() }
    )

    override fun onEnable() {
        val previous = stateFlow.getAndUpdate { current ->
            if (current.isRunning) {
                current
            } else {
                current.copy(isRunning = true, epoch = current.epoch + 1L)
            }
        }
        if (previous.isRunning) return
        val epoch = previous.epoch + 1L
        if (!isActiveEpoch(epoch)) return
        lifecycleScope.launch {
            triggerFlow
                .distinctUntilChanged { old, new -> old === new }
                .collect { trigger ->
                    if (!isActiveEpoch(epoch)) {
                        cancel()
                        return@collect
                    }
                    if (trigger != null) {
                        activate(trigger, epoch)
                    } else {
                        deactivateForEpoch(epoch)
                    }
                }
        }
    }

    override fun onReload() {
        val current = stateFlow.value.active?.instance ?: return
        lifecycleSelector(current).onReload()
    }

    override fun onDisable() {
        val previous = stateFlow.getAndUpdate { current ->
            current.copy(
                isRunning = false,
                epoch = current.epoch + 1L,
                active = null
            )
        }
        lifecycleScope.coroutineContext.cancelChildren()
        val activeInstance = previous.active?.instance
        if (activeInstance != null) {
            disableInstance(activeInstance)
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
        val activeEntryFlow = stateFlow
            .map { state -> state.active }
            .distinctUntilChanged { old, new -> old === new }
        val parentTriggerFlow: Flow<ActiveEntry<T>?> = combine(activeEntryFlow, enabledFlow) { entry, enabled ->
            if (enabled) entry else null
        }
        return ReactiveLifecycle(
            triggerFlow = parentTriggerFlow,
            scope = scope,
            logger = logger,
            lifecycleSelector = lifecycleSelector,
            instanceFactory = { trigger ->
                @Suppress("UNCHECKED_CAST")
                val entry = trigger as ActiveEntry<T>
                factory(entry.instance)
            }
        )
    }

    private fun isActiveEpoch(epoch: Long): Boolean {
        val state = stateFlow.value
        return state.isRunning && state.epoch == epoch
    }

    private fun activate(trigger: Any, epoch: Long) {
        deactivateForEpoch(epoch)
        if (!isActiveEpoch(epoch)) return
        val instance = runCatching { instanceFactory(trigger) }
            .propagateCancellationException()
            .getOrElse { t ->
                logger.error(t) { "#activate failed to create instance" }
                return
            }
        if (!isActiveEpoch(epoch)) return
        runCatching { lifecycleSelector(instance).onEnable() }
            .propagateCancellationException()
            .onFailure { t ->
                logger.error(t) { "#activate failed to enable ${instance::class.simpleName}" }
                return
            }
        val entry = ActiveEntry(epoch, instance)
        val previous = stateFlow.getAndUpdate { current ->
            if (current.isRunning && current.epoch == epoch) {
                current.copy(active = entry)
            } else {
                current
            }
        }
        val published = previous.isRunning && previous.epoch == epoch
        if (!published) {
            disableInstance(instance)
            return
        }
        val previousActive = previous.active?.instance
        if (previousActive != null) {
            disableInstance(previousActive)
        }
    }

    private fun deactivateForEpoch(epoch: Long) {
        val previous = stateFlow.getAndUpdate { current ->
            if (current.active?.epoch == epoch) {
                current.copy(active = null)
            } else {
                current
            }
        }
        val deactivated = previous.active
            ?.takeIf { entry -> entry.epoch == epoch }
            ?.instance
        if (deactivated != null) {
            disableInstance(deactivated)
        }
    }

    private fun disableInstance(instance: T) {
        runCatching { lifecycleSelector(instance).onDisable() }
            .propagateCancellationException()
            .onFailure { t ->
                logger.error(t) { "#disableInstance failed to disable ${instance::class.simpleName}" }
            }
    }

    private class ActiveEntry<out T : Any>(
        val epoch: Long,
        val instance: T
    )

    private data class LifecycleState<out T : Any>(
        val isRunning: Boolean,
        val epoch: Long,
        val active: ActiveEntry<T>?
    )
}
