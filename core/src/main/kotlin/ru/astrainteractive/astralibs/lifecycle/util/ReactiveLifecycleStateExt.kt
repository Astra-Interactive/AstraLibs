package ru.astrainteractive.astralibs.lifecycle.util

import ru.astrainteractive.astralibs.lifecycle.model.ReactiveLifecycleState

internal fun <T : Any> ReactiveLifecycleState<T>.activeOrNull(): ReactiveLifecycleState.Running.Active<T>? {
    return this as? ReactiveLifecycleState.Running.Active<T>
}

internal fun <T : Any> ReactiveLifecycleState<T>.start(): ReactiveLifecycleState<T> {
    return when (this) {
        is ReactiveLifecycleState.Stopped -> ReactiveLifecycleState.Running.Idle(epoch = epoch + 1L)
        is ReactiveLifecycleState.Running -> this
    }
}

internal fun <T : Any> ReactiveLifecycleState<T>.stop(): ReactiveLifecycleState<T> {
    return ReactiveLifecycleState.Stopped(epoch = epoch + 1L)
}

internal fun <T : Any> ReactiveLifecycleState<T>.publish(
    epoch: Long,
    instance: T
): ReactiveLifecycleState<T> {
    if (!isEpochActive(epoch)) return this
    return ReactiveLifecycleState.Running.Active(epoch = epoch, instance = instance)
}

internal fun <T : Any> ReactiveLifecycleState<T>.clearEpoch(epoch: Long): ReactiveLifecycleState<T> {
    if (this is ReactiveLifecycleState.Running.Active && this.epoch == epoch) {
        return ReactiveLifecycleState.Running.Idle(epoch = epoch)
    }
    return this
}

internal fun ReactiveLifecycleState<*>.isEpochActive(epoch: Long): Boolean {
    return this is ReactiveLifecycleState.Running && this.epoch == epoch
}
