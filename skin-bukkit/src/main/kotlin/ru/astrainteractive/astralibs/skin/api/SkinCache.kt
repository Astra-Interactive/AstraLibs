package ru.astrainteractive.astralibs.skin.api

import ru.astrainteractive.astralibs.skin.model.CachedSkin
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.astralibs.skin.model.SkinCachePutResult
import java.util.UUID
import kotlin.time.Duration
import kotlin.time.Instant

internal interface SkinCache {
    fun findFresh(uuid: UUID, now: Instant): PlayerSkin?

    fun findStale(uuid: UUID, now: Instant): PlayerSkin?

    fun isFresh(uuid: UUID, now: Instant): Boolean

    fun readEntryVersion(uuid: UUID): Long

    fun putFresh(
        uuid: UUID,
        skin: PlayerSkin,
        now: Instant,
        diskWriteThrottle: Duration,
        expectedVersion: Long? = null
    ): SkinCachePutResult

    fun rollbackPersistedTimestamp(uuid: UUID, expectedTimestamp: Instant?)

    fun putFromDiskIfFresher(uuid: UUID, cached: CachedSkin, now: Instant): Boolean

    fun seedStaleFromDisk(uuid: UUID, cached: CachedSkin, now: Instant): Boolean

    fun recordNegative(uuid: UUID, now: Instant, ttl: Duration)

    fun evictIfNeeded()
}
