package ru.astrainteractive.astralibs.skin.storage

import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration
import ru.astrainteractive.astralibs.skin.model.CachedSkin
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.astralibs.skin.model.SkinRepositoryConfig

internal class SkinMemoryCache(
    private val config: SkinRepositoryConfig,
    private val interner: SkinInterner = SkinInterner()
) {
    internal data class PutResult(
        val changed: Boolean,
        val shouldPersist: Boolean,
        val needsEviction: Boolean,
        val persistedTimestamp: Long
    )

    private class MemoryEntry(
        val skin: PlayerSkin?,
        val updatedAtMillis: Long,
        val expiresAtMillis: Long,
        val persistedAtMillis: Long,
        @Volatile var lastAccessedAtMillis: Long
    )

    private data class CacheKeyAge(
        val uuid: UUID,
        val lastAccessedAtMillis: Long,
        val updatedAtMillis: Long
    )

    private val memoryCache = ConcurrentHashMap<UUID, MemoryEntry>()
    private val evictionLock = Any()

    fun findFresh(uuid: UUID, now: Long): PlayerSkin? {
        val entry = memoryCache[uuid] ?: return null
        val skin = entry.skin ?: return null
        if (now >= entry.expiresAtMillis) return null
        entry.lastAccessedAtMillis = now
        return skin
    }

    fun findStale(uuid: UUID, now: Long): PlayerSkin? {
        val entry = memoryCache[uuid] ?: return null
        val skin = entry.skin ?: return null
        entry.lastAccessedAtMillis = now
        return skin
    }

    fun isFresh(uuid: UUID, now: Long): Boolean {
        val entry = memoryCache[uuid] ?: return false
        return now < entry.expiresAtMillis
    }

    fun needsEviction(): Boolean {
        val maxEntries = config.maxMemoryEntries
        if (maxEntries <= 0) return memoryCache.isNotEmpty()
        return memoryCache.size > maxEntries
    }

    fun putFresh(
        uuid: UUID,
        skin: PlayerSkin,
        now: Long,
        diskWriteThrottle: Duration = config.diskWriteThrottle
    ): PutResult {
        val canonicalSkin = interner.intern(skin)
        val expiresAt = now + config.freshTtl.inWholeMilliseconds
        val throttleMillis = diskWriteThrottle.inWholeMilliseconds
        var changed = false
        var shouldPersist = false
        var persistedTimestamp = 0L
        memoryCache.compute(uuid) { _, existing ->
            changed = existing?.skin != canonicalSkin
            val persistNow = changed ||
                existing == null ||
                existing.persistedAtMillis == 0L ||
                (now - existing.persistedAtMillis >= throttleMillis)
            shouldPersist = persistNow
            persistedTimestamp = if (persistNow) now else 0L
            val nextPersistedAt = if (persistNow) now else existing.persistedAtMillis
            MemoryEntry(
                skin = canonicalSkin,
                updatedAtMillis = now,
                expiresAtMillis = expiresAt,
                persistedAtMillis = nextPersistedAt,
                lastAccessedAtMillis = now
            )
        }
        return PutResult(
            changed = changed,
            shouldPersist = shouldPersist,
            needsEviction = needsEviction(),
            persistedTimestamp = persistedTimestamp
        )
    }

    fun rollbackPersistedTimestamp(uuid: UUID, expectedTimestamp: Long) {
        if (expectedTimestamp <= 0L) return
        memoryCache.computeIfPresent(uuid) { _, existing ->
            if (existing.persistedAtMillis != expectedTimestamp) return@computeIfPresent existing
            MemoryEntry(
                skin = existing.skin,
                updatedAtMillis = existing.updatedAtMillis,
                expiresAtMillis = existing.expiresAtMillis,
                persistedAtMillis = 0L,
                lastAccessedAtMillis = existing.lastAccessedAtMillis
            )
        }
    }

    fun putFromDiskIfFresher(uuid: UUID, cached: CachedSkin, now: Long): Boolean {
        val canonicalSkin = interner.intern(cached.skin)
        val expiresAt = cached.updatedAtEpochMillis + config.freshTtl.inWholeMilliseconds
        var changed = false
        memoryCache.compute(uuid) { _, existing ->
            val keepExisting = existing != null &&
                existing.skin != null &&
                existing.updatedAtMillis >= cached.updatedAtEpochMillis
            if (keepExisting) return@compute existing
            changed = existing?.skin != canonicalSkin
            MemoryEntry(
                skin = canonicalSkin,
                updatedAtMillis = cached.updatedAtEpochMillis,
                expiresAtMillis = expiresAt,
                persistedAtMillis = cached.updatedAtEpochMillis,
                lastAccessedAtMillis = now
            )
        }
        return changed
    }

    fun seedStaleFromDisk(uuid: UUID, cached: CachedSkin, now: Long): Boolean {
        val canonicalSkin = interner.intern(cached.skin)
        val expiresAt = cached.updatedAtEpochMillis + config.freshTtl.inWholeMilliseconds
        var changed = false
        memoryCache.compute(uuid) { _, existing ->
            if (existing != null && existing.skin != null) return@compute existing
            changed = true
            MemoryEntry(
                skin = canonicalSkin,
                updatedAtMillis = cached.updatedAtEpochMillis,
                expiresAtMillis = expiresAt,
                persistedAtMillis = cached.updatedAtEpochMillis,
                lastAccessedAtMillis = now
            )
        }
        return changed
    }

    fun recordNegative(uuid: UUID, now: Long, ttl: Duration) {
        val expiresAt = now + ttl.inWholeMilliseconds
        memoryCache.compute(uuid) { _, existing ->
            if (existing != null && existing.skin != null) {
                return@compute MemoryEntry(
                    skin = existing.skin,
                    updatedAtMillis = existing.updatedAtMillis,
                    expiresAtMillis = expiresAt,
                    persistedAtMillis = existing.persistedAtMillis,
                    lastAccessedAtMillis = now
                )
            }
            MemoryEntry(
                skin = null,
                updatedAtMillis = now,
                expiresAtMillis = expiresAt,
                persistedAtMillis = 0L,
                lastAccessedAtMillis = now
            )
        }
    }

    fun evictIfNeeded() {
        val maxEntries = config.maxMemoryEntries
        if (maxEntries <= 0) {
            memoryCache.clear()
            return
        }
        if (memoryCache.size <= maxEntries) return
        synchronized(evictionLock) {
            val excess = memoryCache.size - maxEntries
            if (excess <= 0) return
            val ordered = memoryCache.entries
                .map { entry ->
                    CacheKeyAge(
                        uuid = entry.key,
                        lastAccessedAtMillis = entry.value.lastAccessedAtMillis,
                        updatedAtMillis = entry.value.updatedAtMillis
                    )
                }
                .sortedWith(
                    compareBy<CacheKeyAge>(CacheKeyAge::lastAccessedAtMillis)
                        .thenBy(CacheKeyAge::updatedAtMillis)
                )
            val headroomBatch = (maxEntries / 10).coerceAtLeast(1)
            val removeCount = maxOf(excess, headroomBatch).coerceAtMost(ordered.size)
            ordered.take(removeCount).forEach { entry ->
                memoryCache.remove(entry.uuid)
            }
        }
    }
}
