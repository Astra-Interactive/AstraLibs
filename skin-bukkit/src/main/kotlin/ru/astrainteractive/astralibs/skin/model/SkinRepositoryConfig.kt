package ru.astrainteractive.astralibs.skin.model

import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

public data class SkinRepositoryConfig(
    val freshTtl: Duration = 15.minutes,
    val missTtl: Duration = 60.seconds,
    val errorTtl: Duration = 15.seconds,
    val maxMemoryEntries: Int = 1000,
    val maxDiskEntries: Int = 5000,
    val storageConcurrency: Int = 3,
    val networkConcurrency: Int = 1,
    val errorLogInterval: Duration = 5.minutes,
    val diskWriteThrottle: Duration = 5.minutes
)
