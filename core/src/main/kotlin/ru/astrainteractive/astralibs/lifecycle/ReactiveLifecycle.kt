package ru.astrainteractive.astralibs.lifecycle

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import ru.astrainteractive.klibs.mikro.core.coroutines.propagateCancellationException
import ru.astrainteractive.klibs.mikro.core.logging.Logger
import ru.astrainteractive.klibs.mikro.core.logging.StubLogger
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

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
    private val stateLock = Any()
    private val isRunning = AtomicBoolean(false)
    private val generation = AtomicLong(0L)
    private val activeRef = AtomicReference<ActiveEntry<T>?>(null)
    private val collectorJob = AtomicReference<Job?>(null)
    private val _activeEntry = MutableStateFlow<ActiveEntry<T>?>(null)
    private val _activeState = MutableStateFlow<T?>(null)

    /** Currently active instance, or `null` when disabled. */
    public val activeState: StateFlow<T?> = _activeState.asStateFlow()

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
        val epoch = synchronized(stateLock) {
            if (!isRunning.compareAndSet(false, true)) return
            generation.incrementAndGet()
        }
        val job = scope.launch {
            triggerFlow
                .distinctUntilChanged { old, new -> old === new }
                .collect { trigger ->
                    if (!isActiveEpoch(epoch)) return@collect
                    if (trigger != null) {
                        activate(trigger, epoch)
                    } else {
                        deactivateForEpoch(epoch)
                    }
                }
        }
        val previousJob = synchronized(stateLock) {
            if (!isActiveEpoch(epoch)) {
                job.cancel()
                return
            }
            collectorJob.getAndSet(job)
        }
        previousJob?.cancel()
    }

    override fun onReload() {
        val current = activeRef.get()?.instance ?: return
        lifecycleSelector(current).onReload()
    }

    override fun onDisable() {
        val previousJob: Job?
        val current: T?
        synchronized(stateLock) {
            isRunning.set(false)
            generation.incrementAndGet()
            previousJob = collectorJob.getAndSet(null)
            current = clearActiveLocked()
        }
        previousJob?.cancel()
        if (current != null) {
            disableInstance(current)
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
        val parentTriggerFlow: Flow<ActiveEntry<T>?> = combine(_activeEntry, enabledFlow) { entry, enabled ->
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
        return isRunning.get() && generation.get() == epoch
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
        val published = synchronized(stateLock) {
            if (!isActiveEpoch(epoch)) {
                false
            } else {
                activeRef.set(entry)
                _activeEntry.value = entry
                _activeState.value = instance
                true
            }
        }
        if (!published) {
            disableInstance(instance)
        }
    }

    private fun deactivateForEpoch(epoch: Long) {
        val current = synchronized(stateLock) {
            val existing = activeRef.get() ?: return
            if (existing.epoch != epoch) return
            clearActiveLocked()
        }
        if (current != null) {
            disableInstance(current)
        }
    }

    private fun clearActiveLocked(): T? {
        val current = activeRef.getAndSet(null) ?: return null
        _activeEntry.value = null
        _activeState.value = null
        return current.instance
    }

    private fun disableInstance(instance: T) {
        runCatching { lifecycleSelector(instance).onDisable() }
            .propagateCancellationException()
            .onFailure { t ->
                logger.error(t) { "#disableInstance failed to disable ${instance::class.simpleName}" }
            }
    }

    private class ActiveEntry<out T : Any>(val epoch: Long, val instance: T)
}
