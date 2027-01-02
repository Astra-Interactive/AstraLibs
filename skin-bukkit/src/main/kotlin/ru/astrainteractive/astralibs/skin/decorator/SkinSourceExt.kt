@file:JvmName("CachingSkinSourceKt")

package ru.astrainteractive.astralibs.skin.decorator

import kotlinx.coroutines.CoroutineDispatcher
import ru.astrainteractive.astralibs.skin.api.SkinSource
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

public fun SkinSource.toCached(
    dispatcher: CoroutineDispatcher,
    timeToLive: Duration = 5.minutes,
    missTimeToLive: Duration = 30.seconds,
    maxSize: Long = 1000L
): SkinSource {
    return CachingSkinSource(
        delegate = this,
        dispatcher = dispatcher,
        timeToLive = timeToLive,
        missTimeToLive = missTimeToLive,
        maxSize = maxSize
    )
}
