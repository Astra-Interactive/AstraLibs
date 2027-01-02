package ru.astrainteractive.astralibs.skin.pipeline

internal sealed interface StorageStageResult {
    data object Completed : StorageStageResult

    data class NeedsNetwork(val priorError: Throwable?) : StorageStageResult
}
