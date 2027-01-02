package ru.astrainteractive.astralibs.lifecycle

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.map
import ru.astrainteractive.astralibs.lifecycle.model.ActiveLifecycleEntry
import ru.astrainteractive.astralibs.lifecycle.model.ReactiveLifecycleState
import ru.astrainteractive.astralibs.lifecycle.util.clearEpoch
import ru.astrainteractive.astralibs.lifecycle.util.isEpochActive
import ru.astrainteractive.astralibs.lifecycle.util.publish
import ru.astrainteractive.astralibs.lifecycle.util.start
import ru.astrainteractive.astralibs.lifecycle.util.stop
import ru.astrainteractive.klibs.mikro.core.util.mapStateFlow

internal class ReactiveLifecycleSlot<T : Any>(
    private val controller: SafeLifecycleController<T>
) {
    private val stateFlow = MutableStateFlow(
        ReactiveLifecycleState<T>(
            isRunning = false,
            epoch = 0L,
            active = null
        )
    )

    val activeState: StateFlow<T?> = stateFlow.mapStateFlow { state -> state.active?.instance }

    val activeEntryFlow: Flow<ActiveLifecycleEntry<T>?> = stateFlow
        .map { state -> state.active }
        .distinctUntilChanged { old, new -> old === new }

    fun isEpochActive(epoch: Long): Boolean = stateFlow.value.isEpochActive(epoch)

    fun startEpoch(): Long? {
        val previous = stateFlow.getAndUpdate(ReactiveLifecycleState<T>::start)
        return if (previous.isRunning) null else previous.epoch + 1L
    }

    fun stop(): T? {
        val previous = stateFlow.getAndUpdate(ReactiveLifecycleState<T>::stop)
        return previous.active?.instance
    }

    fun disable(instance: T) {
        controller.disable(instance)
    }

    fun reloadActive() {
        stateFlow.value.active?.instance?.let(controller::reload)
    }

    fun activate(epoch: Long, factory: () -> T) {
        deactivate(epoch)
        if (!isEpochActive(epoch)) return
        val instance = controller.create(factory) ?: return
        if (!isEpochActive(epoch)) return
        if (!controller.enable(instance)) return
        val entry = ActiveLifecycleEntry(epoch, instance)
        val previous = stateFlow.getAndUpdate { current -> current.publish(entry) }
        if (!previous.isEpochActive(epoch)) {
            controller.disable(instance)
            return
        }
        if (previous.active != null) {
            controller.disable(previous.active.instance)
        }
    }

    fun deactivate(epoch: Long) {
        val previous = stateFlow.getAndUpdate { current -> current.clearEpoch(epoch) }
        previous.active
            ?.takeIf { entry -> entry.epoch == epoch }
            ?.instance
            ?.let(controller::disable)
    }
}
