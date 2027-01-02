package ru.astrainteractive.astralibs.skin.logging

import ru.astrainteractive.astralibs.skin.api.SkinErrorLogger
import ru.astrainteractive.klibs.mikro.core.logging.Logger
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.reflect.KClass
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Instant

internal class RateLimitedSkinErrorLogger(
    private val interval: Duration,
    private val clock: Clock,
    private val logger: Logger
) : SkinErrorLogger {
    private val lastLoggedAt = ConcurrentHashMap<KClass<out Throwable>, Instant>()

    override fun log(t: Throwable, context: String) {
        val now = clock.now()
        val shouldLog = AtomicBoolean(false)
        lastLoggedAt.compute(t::class) { _, previous ->
            if (previous != null && now - previous < interval) {
                return@compute previous
            }
            shouldLog.set(true)
            now
        }
        if (!shouldLog.get()) return
        logger.error(t) { "#$context skin operation failed" }
    }
}
