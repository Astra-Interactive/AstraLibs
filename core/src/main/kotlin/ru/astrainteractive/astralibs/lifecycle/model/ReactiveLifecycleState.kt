package ru.astrainteractive.astralibs.lifecycle.model

internal sealed interface ReactiveLifecycleState<out T : Any> {
    val epoch: Long

    data class Stopped(
        override val epoch: Long
    ) : ReactiveLifecycleState<Nothing>

    sealed interface Running<out T : Any> : ReactiveLifecycleState<T> {
        data class Idle(
            override val epoch: Long
        ) : Running<Nothing>

        data class Active<out T : Any>(
            override val epoch: Long,
            val instance: T
        ) : Running<T>
    }
}
