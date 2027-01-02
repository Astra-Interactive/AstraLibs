package ru.astrainteractive.astralibs.skin.model

internal sealed interface StorageStageResult {
    data class Completed(val changed: Boolean) : StorageStageResult

    data class NeedsNetwork(
        val priorError: Throwable?,
        val changed: Boolean
    ) : StorageStageResult
}
