package ru.astrainteractive.astralibs.lifecycle

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.map
import ru.astrainteractive.astralibs.lifecycle.model.ReactiveLifecycleState
import ru.astrainteractive.astralibs.lifecycle.util.activeOrNull
import ru.astrainteractive.astralibs.lifecycle.util.clearEpoch
import ru.astrainteractive.astralibs.lifecycle.util.isEpochActive
import ru.astrainteractive.astralibs.lifecycle.util.publish
import ru.astrainteractive.astralibs.lifecycle.util.start
import ru.astrainteractive.astralibs.lifecycle.util.stop
import ru.astrainteractive.klibs.mikro.core.util.mapStateFlow

internal class ReactiveLifecycleSlot<T : Any>(
    private val lifecycleSelector: (T) -> Lifecycle
) {
    private val stateFlow = MutableStateFlow<ReactiveLifecycleState<T>>(
        ReactiveLifecycleState.Stopped(epoch = 0L)
    )

    val activeState: StateFlow<T?> = stateFlow.mapStateFlow { state -> state.activeOrNull()?.instance }

    val activeEntryFlow: Flow<ReactiveLifecycleState.Running.Active<T>?> = stateFlow
        .map { state -> state.activeOrNull() }
        .distinctUntilChanged { old, new -> old === new }

    fun isEpochActive(epoch: Long): Boolean = stateFlow.value.isEpochActive(epoch)

    fun startEpoch(): Long? {
        val previous = stateFlow.getAndUpdate(ReactiveLifecycleState<T>::start)
        return if (previous is ReactiveLifecycleState.Stopped) previous.epoch + 1L else null
    }

    fun stop(): T? {
        val previous = stateFlow.getAndUpdate(ReactiveLifecycleState<T>::stop)
        return previous.activeOrNull()?.instance
    }

    fun disable(instance: T) {
        lifecycleSelector(instance).onDisable()
    }

    fun reloadActive() {
        stateFlow.value.activeOrNull()?.instance?.let(lifecycleSelector)?.onReload()
    }

    fun activate(epoch: Long, instance: T) {
        if (!isEpochActive(epoch)) return
        lifecycleSelector(instance).onEnable()
        val previous = stateFlow.getAndUpdate { current -> current.publish(epoch, instance) }
        if (!previous.isEpochActive(epoch)) {
            lifecycleSelector(instance).onDisable()
            return
        }
        previous.activeOrNull()?.instance?.let(lifecycleSelector)?.onDisable()
    }

    fun deactivate(epoch: Long) {
        val previous = stateFlow.getAndUpdate { current -> current.clearEpoch(epoch) }
        previous.activeOrNull()
            ?.takeIf { entry -> entry.epoch == epoch }
            ?.instance
            ?.let(lifecycleSelector)
            ?.onDisable()
    }
}
