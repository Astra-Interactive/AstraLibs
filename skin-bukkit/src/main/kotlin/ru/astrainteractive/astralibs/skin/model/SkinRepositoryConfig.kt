package ru.astrainteractive.astralibs.skin.model

import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

public data class SkinRepositoryConfig(
    val freshTtl: Duration,
    val missTtl: Duration,
    val errorTtl: Duration,
    val maxMemoryEntries: Int,
    val maxDiskEntries: Int,
    val storageConcurrency: Int,
    val networkConcurrency: Int,
    val errorLogInterval: Duration,
    val diskWriteThrottle: Duration
) {
    public companion object {
        public val Default: SkinRepositoryConfig = SkinRepositoryConfig(
            freshTtl = 15.minutes,
            missTtl = 60.seconds,
            errorTtl = 15.seconds,
            maxMemoryEntries = 1000,
            maxDiskEntries = 5000,
            storageConcurrency = 3,
            networkConcurrency = 1,
            errorLogInterval = 5.minutes,
            diskWriteThrottle = 5.minutes
        )
    }
}
