package ru.astrainteractive.astralibs.skin.pipeline

import java.util.concurrent.ConcurrentHashMap
import kotlin.reflect.KClass
import kotlin.time.Duration
import ru.astrainteractive.klibs.mikro.core.logging.Logger

internal class RateLimitedErrorLogger(
    private val interval: Duration,
    private val clockMillis: () -> Long,
    private val logger: Logger
) {
    private val lastLoggedAt = ConcurrentHashMap<KClass<out Throwable>, Long>()

    fun log(throwable: Throwable, context: String) {
        val now = clockMillis()
        val intervalMillis = interval.inWholeMilliseconds
        var shouldLog = false
        lastLoggedAt.compute(throwable::class) { _, previous ->
            if (previous != null && now - previous < intervalMillis) {
                return@compute previous
            }
            shouldLog = true
            now
        }
        if (!shouldLog) return
        logger.error(throwable) { "#$context skin operation failed" }
    }
}
