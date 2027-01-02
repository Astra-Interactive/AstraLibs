package ru.astrainteractive.astralibs.skin.storage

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

class SkinMemoryCacheTest {
    @Test
    fun GIVEN_equal_skins_under_different_uuids_WHEN_put_fresh_THEN_find_fresh_returns_same_reference() {
        val cache = SkinMemoryCache(config = SkinRepositoryConfig(freshTtl = 15.minutes))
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

        cache.putFresh(uuid = uuid1, skin = firstSkin, now = 1_000L)
        cache.putFresh(uuid = uuid2, skin = secondSkin, now = 1_000L)

        val cached1 = cache.findFresh(uuid = uuid1, now = 2_000L)
        val cached2 = cache.findFresh(uuid = uuid2, now = 2_000L)

        assertSame(cached1, cached2)
        assertEquals(firstSkin, cached1)
    }

    @Test
    fun GIVEN_entries_exceeding_max_memory_WHEN_evict_if_needed_called_THEN_evicts_oldest_with_ten_percent_headroom() {
        val cache = SkinMemoryCache(
            config = SkinRepositoryConfig(maxMemoryEntries = 20, freshTtl = 15.minutes)
        )
        val uuids = List(21) { UUID.randomUUID() }
        uuids.forEachIndexed { index, uuid ->
            cache.putFresh(
                uuid = uuid,
                skin = PlayerSkin(value = "skin-$index", signature = null),
                now = (index + 1) * 1_000L
            )
        }
        assertEquals("skin-0", cache.findFresh(uuid = uuids[0], now = 30_000L)?.value)
        assertTrue(cache.needsEviction())

        cache.evictIfNeeded()

        assertFalse(cache.needsEviction())
        assertNull(cache.findFresh(uuid = uuids[1], now = 31_000L))
        assertNull(cache.findFresh(uuid = uuids[2], now = 31_000L))
        assertEquals("skin-0", cache.findFresh(uuid = uuids[0], now = 31_000L)?.value)
        uuids.drop(3).forEachIndexed { offset, uuid ->
            assertEquals("skin-${offset + 3}", cache.findFresh(uuid = uuid, now = 31_000L)?.value)
        }
    }

    @Test
    fun GIVEN_stale_skin_WHEN_negative_recorded_THEN_find_stale_preserves_skin_and_respects_negative_ttl() {
        val cache = SkinMemoryCache(
            config = SkinRepositoryConfig(freshTtl = 10.seconds, errorTtl = 15.seconds)
        )
        val uuid = UUID.randomUUID()
        val staleSkin = PlayerSkin(value = "stale-value", signature = "stale-sig")

        cache.putFresh(uuid = uuid, skin = staleSkin, now = 1_000L)

        assertNull(cache.findFresh(uuid = uuid, now = 11_000L))
        assertFalse(cache.isFresh(uuid = uuid, now = 11_000L))
        assertEquals(staleSkin, cache.findStale(uuid = uuid, now = 11_000L))

        cache.recordNegative(uuid = uuid, now = 11_000L, ttl = 15.seconds)

        assertTrue(cache.isFresh(uuid = uuid, now = 25_999L))
        assertEquals(staleSkin, cache.findStale(uuid = uuid, now = 25_999L))
        assertFalse(cache.isFresh(uuid = uuid, now = 26_000L))
        assertEquals(staleSkin, cache.findStale(uuid = uuid, now = 26_000L))
    }
}
