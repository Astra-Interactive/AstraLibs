package ru.astrainteractive.astralibs.skin.model

internal sealed interface SkinWorkTask {
    val owner: SkinOwner
    val requestKey: Any?
    val generation: Long

    data class Storage(
        override val owner: SkinOwner,
        override val requestKey: Any?,
        override val generation: Long
    ) : SkinWorkTask

    data class Network(
        override val owner: SkinOwner,
        override val requestKey: Any?,
        override val generation: Long,
        val priorError: Throwable?
    ) : SkinWorkTask
}
