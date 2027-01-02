package ru.astrainteractive.astralibs.lifecycle.model

internal data class ActiveLifecycleEntry<out T : Any>(
    val epoch: Long,
    val instance: T
)

internal data class ReactiveLifecycleState<out T : Any>(
    val isRunning: Boolean,
    val epoch: Long,
    val active: ActiveLifecycleEntry<T>?
)
