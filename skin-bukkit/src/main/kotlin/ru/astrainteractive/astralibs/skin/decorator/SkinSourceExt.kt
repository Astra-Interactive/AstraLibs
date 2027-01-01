package ru.astrainteractive.astralibs.skin.decorator

import ru.astrainteractive.astralibs.skin.api.SkinSource
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

@Suppress("UtilShape")
public fun SkinSource.toCached(
    timeToLive: Duration = 5.minutes,
    maxSize: Long = 1000L
): SkinSource {
    return CachingSkinSource(
        delegate = this,
        timeToLive = timeToLive,
        maxSize = maxSize
    )
}
