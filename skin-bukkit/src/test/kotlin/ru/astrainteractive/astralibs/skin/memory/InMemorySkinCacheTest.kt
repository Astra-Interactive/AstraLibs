package ru.astrainteractive.astralibs.skin.memory

import ru.astrainteractive.astralibs.skin.model.CachedSkin
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.astralibs.skin.model.SkinRepositoryConfig
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class InMemorySkinCacheTest {
    @Test
    fun GIVEN_equal_skins_under_different_uuids_WHEN_put_fresh_THEN_find_fresh_returns_same_reference() {
        val config = SkinRepositoryConfig.Default.copy(freshTtl = 15.minutes)
        val cache = InMemorySkinCache(config = config, interner = SkinInterner())
        val uuid1 = UUID.randomUUID()
        val uuid2 = UUID.randomUUID()
        val firstSkin = PlayerSkin(
            value = String("shared-value".toCharArray()),
            signature = String("shared-sig".toCharArray())
        )
        val secondSkin = PlayerSkin(
            value = String("shared-value".toCharArray()),
            signature = String("shared-sig".toCharArray())
        )
        assertNotSame(firstSkin, secondSkin)

        val t1 = Instant.fromEpochMilliseconds(1_000L)
        val t2 = Instant.fromEpochMilliseconds(2_000L)
        cache.putFresh(uuid = uuid1, skin = firstSkin, now = t1, diskWriteThrottle = config.diskWriteThrottle)
        cache.putFresh(uuid = uuid2, skin = secondSkin, now = t1, diskWriteThrottle = config.diskWriteThrottle)

        val cached1 = cache.findFresh(uuid = uuid1, now = t2)
        val cached2 = cache.findFresh(uuid = uuid2, now = t2)

        assertSame(cached1, cached2)
        assertEquals(firstSkin, cached1)
    }

    @Test
    fun GIVEN_entries_exceeding_max_memory_WHEN_evict_if_needed_called_THEN_evicts_oldest_with_headroom() {
        val config = SkinRepositoryConfig.Default.copy(maxMemoryEntries = 20, freshTtl = 15.minutes)
        val cache = InMemorySkinCache(config = config, interner = SkinInterner())
        val uuids = List(21) { UUID.randomUUID() }
        var lastNeedsEviction = false
        uuids.forEachIndexed { index, uuid ->
            val result = cache.putFresh(
                uuid = uuid,
                skin = PlayerSkin(value = "skin-$index", signature = null),
                now = Instant.fromEpochMilliseconds((index + 1) * 1_000L),
                diskWriteThrottle = config.diskWriteThrottle
            )
            lastNeedsEviction = result.needsEviction
        }
        val touchTime = Instant.fromEpochMilliseconds(30_000L)
        val verifyTime = Instant.fromEpochMilliseconds(31_000L)
        assertEquals("skin-0", cache.findFresh(uuid = uuids[0], now = touchTime)?.value)
        assertTrue(lastNeedsEviction)

        cache.evictIfNeeded()

        assertNull(cache.findFresh(uuid = uuids[1], now = verifyTime))
        assertNull(cache.findFresh(uuid = uuids[2], now = verifyTime))
        assertEquals("skin-0", cache.findFresh(uuid = uuids[0], now = verifyTime)?.value)
        uuids.drop(3).forEachIndexed { offset, uuid ->
            assertEquals("skin-${offset + 3}", cache.findFresh(uuid = uuid, now = verifyTime)?.value)
        }
    }

    @Test
    fun GIVEN_stale_skin_WHEN_negative_recorded_THEN_find_stale_preserves_skin_and_respects_ttl() {
        val config = SkinRepositoryConfig.Default.copy(freshTtl = 10.seconds, errorTtl = 15.seconds)
        val cache = InMemorySkinCache(config = config, interner = SkinInterner())
        val uuid = UUID.randomUUID()
        val staleSkin = PlayerSkin(value = "stale-value", signature = "stale-sig")
        val t0 = Instant.fromEpochMilliseconds(1_000L)
        val tExpired = Instant.fromEpochMilliseconds(11_000L)
        val tBeforeNegExpiry = Instant.fromEpochMilliseconds(25_999L)
        val tAtNegExpiry = Instant.fromEpochMilliseconds(26_000L)

        cache.putFresh(uuid = uuid, skin = staleSkin, now = t0, diskWriteThrottle = config.diskWriteThrottle)

        assertNull(cache.findFresh(uuid = uuid, now = tExpired))
        assertFalse(cache.isFresh(uuid = uuid, now = tExpired))
        assertEquals(staleSkin, cache.findStale(uuid = uuid, now = tExpired))

        cache.recordNegative(uuid = uuid, now = tExpired, ttl = 15.seconds)

        assertTrue(cache.isFresh(uuid = uuid, now = tBeforeNegExpiry))
        assertEquals(staleSkin, cache.findStale(uuid = uuid, now = tBeforeNegExpiry))
        assertFalse(cache.isFresh(uuid = uuid, now = tAtNegExpiry))
        assertEquals(staleSkin, cache.findStale(uuid = uuid, now = tAtNegExpiry))
    }

    @Test
    fun GIVEN_persisted_entry_WHEN_timestamp_rolled_back_THEN_next_same_skin_put_requests_persist() {
        val config = SkinRepositoryConfig.Default.copy(diskWriteThrottle = 5.minutes)
        val cache = InMemorySkinCache(config = config, interner = SkinInterner())
        val uuid = UUID.randomUUID()
        val skin = PlayerSkin(value = "rollback-value", signature = "rollback-sig")
        val t0 = Instant.fromEpochMilliseconds(1_000L)
        val t1 = Instant.fromEpochMilliseconds(2_000L)

        val firstResult = cache.putFresh(
            uuid = uuid,
            skin = skin,
            now = t0,
            diskWriteThrottle = config.diskWriteThrottle
        )
        assertTrue(firstResult.shouldPersist)
        assertEquals(t0, firstResult.persistedAt)

        cache.rollbackPersistedTimestamp(uuid = uuid, expectedTimestamp = firstResult.persistedAt)

        val retryResult = cache.putFresh(
            uuid = uuid,
            skin = skin,
            now = t1,
            diskWriteThrottle = config.diskWriteThrottle
        )
        assertFalse(retryResult.changed)
        assertTrue(retryResult.shouldPersist)
        assertEquals(t1, retryResult.persistedAt)
    }

    @Test
    fun GIVEN_fresher_disk_entry_WHEN_put_from_disk_called_THEN_updates_empty_or_negative_cache() {
        val config = SkinRepositoryConfig.Default.copy(freshTtl = 15.minutes, missTtl = 60.seconds)
        val cache = InMemorySkinCache(config = config, interner = SkinInterner())
        val uuid = UUID.randomUUID()
        val diskSkin = PlayerSkin(value = "disk-value", signature = "disk-sig")
        val tMiss = Instant.fromEpochMilliseconds(1_005L)
        val tDisk = Instant.fromEpochMilliseconds(1_000L)
        val tRetry = Instant.fromEpochMilliseconds(61_005L)

        cache.recordNegative(uuid = uuid, now = tMiss, ttl = config.missTtl)
        val changed = cache.putFromDiskIfFresher(
            uuid = uuid,
            cached = CachedSkin(skin = diskSkin, updatedAt = tDisk),
            now = tRetry
        )

        assertTrue(changed)
        assertEquals(diskSkin, cache.findFresh(uuid = uuid, now = tRetry))
    }
}
