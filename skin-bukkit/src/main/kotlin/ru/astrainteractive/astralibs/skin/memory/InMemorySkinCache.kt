package ru.astrainteractive.astralibs.skin.memory

import ru.astrainteractive.astralibs.skin.api.SkinCache
import ru.astrainteractive.astralibs.skin.model.CachedSkin
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.astralibs.skin.model.SkinCachePutResult
import ru.astrainteractive.astralibs.skin.model.SkinRepositoryConfig
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlin.time.Duration
import kotlin.time.Instant

internal class InMemorySkinCache(
    private val config: SkinRepositoryConfig,
    private val interner: SkinInterner
) : SkinCache {
    private val memoryCache = ConcurrentHashMap<UUID, MemoryEntry>()
    private val isEvicting = AtomicBoolean(false)
    private val writeCounter = AtomicLong(0L)

    override fun findFresh(uuid: UUID, now: Instant): PlayerSkin? {
        val entry = memoryCache[uuid] ?: return null
        val skin = entry.skin ?: return null
        if (now >= entry.expiresAt) return null
        entry.lastAccessedEpochMillis.set(now.toEpochMilliseconds())
        return skin
    }

    override fun findStale(uuid: UUID, now: Instant): PlayerSkin? {
        val entry = memoryCache[uuid] ?: return null
        val skin = entry.skin ?: return null
        entry.lastAccessedEpochMillis.set(now.toEpochMilliseconds())
        return skin
    }

    override fun isFresh(uuid: UUID, now: Instant): Boolean {
        val entry = memoryCache[uuid] ?: return false
        return now < entry.expiresAt
    }

    override fun readEntryVersion(uuid: UUID): Long = memoryCache[uuid]?.version ?: 0L

    override fun putFresh(
        uuid: UUID,
        skin: PlayerSkin,
        now: Instant,
        diskWriteThrottle: Duration,
        expectedVersion: Long?
    ): SkinCachePutResult {
        val canonicalSkin = interner.intern(skin)
        val expiresAt = now + config.freshTtl
        val resultRef = AtomicReference<SkinCachePutResult>()
        val skipped = AtomicBoolean(false)
        memoryCache.compute(uuid) { _, existing ->
            val isStaleWrite = expectedVersion != null &&
                existing != null &&
                existing.skin != null &&
                existing.version != expectedVersion
            if (isStaleWrite) {
                skipped.set(true)
                return@compute existing
            }
            val changed = existing?.skin != canonicalSkin
            val lastPersistedAt = existing?.persistedAt
            val persistNow = changed ||
                lastPersistedAt == null ||
                (now - lastPersistedAt >= diskWriteThrottle)
            val nextPersistedAt = if (persistNow) now else lastPersistedAt
            resultRef.set(
                SkinCachePutResult(
                    changed = changed,
                    shouldPersist = persistNow,
                    needsEviction = false,
                    persistedAt = if (persistNow) now else null
                )
            )
            MemoryEntry(
                skin = canonicalSkin,
                updatedAt = now,
                expiresAt = expiresAt,
                persistedAt = nextPersistedAt,
                lastAccessedEpochMillis = AtomicLong(now.toEpochMilliseconds()),
                version = writeCounter.incrementAndGet()
            )
        }
        if (skipped.get()) {
            return SkinCachePutResult(
                changed = false,
                shouldPersist = false,
                needsEviction = false,
                persistedAt = null
            )
        }
        val maxEntries = config.maxMemoryEntries
        val needsEviction = if (maxEntries <= 0) memoryCache.isNotEmpty() else memoryCache.size > maxEntries
        return resultRef.get().copy(needsEviction = needsEviction)
    }

    override fun rollbackPersistedTimestamp(uuid: UUID, expectedTimestamp: Instant?) {
        if (expectedTimestamp == null) return
        memoryCache.computeIfPresent(uuid) { _, existing ->
            if (existing.persistedAt != expectedTimestamp) return@computeIfPresent existing
            MemoryEntry(
                skin = existing.skin,
                updatedAt = existing.updatedAt,
                expiresAt = existing.expiresAt,
                persistedAt = null,
                lastAccessedEpochMillis = existing.lastAccessedEpochMillis,
                version = existing.version
            )
        }
    }

    override fun putFromDiskIfFresher(uuid: UUID, cached: CachedSkin, now: Instant): Boolean {
        val canonicalSkin = interner.intern(cached.skin)
        val expiresAt = cached.updatedAt + config.freshTtl
        val changed = AtomicBoolean(false)
        memoryCache.compute(uuid) { _, existing ->
            val keepExisting = existing != null &&
                existing.skin != null &&
                existing.updatedAt >= cached.updatedAt
            if (keepExisting) return@compute existing
            changed.set(existing?.skin != canonicalSkin)
            MemoryEntry(
                skin = canonicalSkin,
                updatedAt = cached.updatedAt,
                expiresAt = expiresAt,
                persistedAt = cached.updatedAt,
                lastAccessedEpochMillis = AtomicLong(now.toEpochMilliseconds()),
                version = writeCounter.incrementAndGet()
            )
        }
        return changed.get()
    }

    override fun seedStaleFromDisk(uuid: UUID, cached: CachedSkin, now: Instant): Boolean {
        val canonicalSkin = interner.intern(cached.skin)
        val expiresAt = cached.updatedAt + config.freshTtl
        val changed = AtomicBoolean(false)
        memoryCache.compute(uuid) { _, existing ->
            if (existing != null && existing.skin != null) return@compute existing
            changed.set(true)
            MemoryEntry(
                skin = canonicalSkin,
                updatedAt = cached.updatedAt,
                expiresAt = expiresAt,
                persistedAt = cached.updatedAt,
                lastAccessedEpochMillis = AtomicLong(now.toEpochMilliseconds()),
                version = writeCounter.incrementAndGet()
            )
        }
        return changed.get()
    }

    override fun recordNegative(uuid: UUID, now: Instant, ttl: Duration) {
        val expiresAt = now + ttl
        memoryCache.compute(uuid) { _, existing ->
            if (existing != null && existing.skin != null) {
                if (now < existing.expiresAt) return@compute existing
                return@compute MemoryEntry(
                    skin = existing.skin,
                    updatedAt = existing.updatedAt,
                    expiresAt = expiresAt,
                    persistedAt = existing.persistedAt,
                    lastAccessedEpochMillis = AtomicLong(now.toEpochMilliseconds()),
                    version = existing.version
                )
            }
            MemoryEntry(
                skin = null,
                updatedAt = now,
                expiresAt = expiresAt,
                persistedAt = null,
                lastAccessedEpochMillis = AtomicLong(now.toEpochMilliseconds()),
                version = existing?.version ?: 0L
            )
        }
    }

    override fun evictIfNeeded() {
        val maxEntries = config.maxMemoryEntries
        if (maxEntries <= 0) {
            memoryCache.clear()
            return
        }
        if (memoryCache.size <= maxEntries) return
        if (!isEvicting.compareAndSet(false, true)) return
        try {
            val excess = memoryCache.size - maxEntries
            if (excess <= 0) return
            val ordered = memoryCache.entries
                .map { entry ->
                    CacheKeyAge(
                        uuid = entry.key,
                        entry = entry.value,
                        lastAccessedEpochMillis = entry.value.lastAccessedEpochMillis.get(),
                        updatedAt = entry.value.updatedAt
                    )
                }
                .sortedWith(
                    compareBy<CacheKeyAge>(CacheKeyAge::lastAccessedEpochMillis)
                        .thenBy(CacheKeyAge::updatedAt)
                )
            val headroomBatch = (maxEntries / EVICTION_BATCH_DIVISOR).coerceAtLeast(1)
            val removeCount = maxOf(excess, headroomBatch).coerceAtMost(ordered.size)
            ordered.take(removeCount).forEach { candidate ->
                memoryCache.remove(candidate.uuid, candidate.entry)
            }
        } finally {
            isEvicting.set(false)
        }
    }

    private class MemoryEntry(
        val skin: PlayerSkin?,
        val updatedAt: Instant,
        val expiresAt: Instant,
        val persistedAt: Instant?,
        val lastAccessedEpochMillis: AtomicLong,
        val version: Long
    )

    private data class CacheKeyAge(
        val uuid: UUID,
        val entry: MemoryEntry,
        val lastAccessedEpochMillis: Long,
        val updatedAt: Instant
    )

    private companion object {
        const val EVICTION_BATCH_DIVISOR: Int = 10
    }
}
