package ru.astrainteractive.astralibs.lifecycle.util

import ru.astrainteractive.astralibs.lifecycle.model.ActiveLifecycleEntry
import ru.astrainteractive.astralibs.lifecycle.model.ReactiveLifecycleState

internal fun <T : Any> ReactiveLifecycleState<T>.start(): ReactiveLifecycleState<T> {
    if (isRunning) return this
    return copy(isRunning = true, epoch = epoch + 1L)
}

internal fun <T : Any> ReactiveLifecycleState<T>.stop(): ReactiveLifecycleState<T> {
    return copy(
        isRunning = false,
        epoch = epoch + 1L,
        active = null
    )
}

internal fun <T : Any> ReactiveLifecycleState<T>.publish(
    entry: ActiveLifecycleEntry<T>
): ReactiveLifecycleState<T> {
    if (!isEpochActive(entry.epoch)) return this
    return copy(active = entry)
}

internal fun <T : Any> ReactiveLifecycleState<T>.clearEpoch(epoch: Long): ReactiveLifecycleState<T> {
    if (active?.epoch != epoch) return this
    return copy(active = null)
}

internal fun <T : Any> ReactiveLifecycleState<T>.isEpochActive(epoch: Long): Boolean {
    return isRunning && this.epoch == epoch
}
