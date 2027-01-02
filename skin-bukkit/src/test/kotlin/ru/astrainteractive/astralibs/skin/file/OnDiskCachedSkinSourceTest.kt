package ru.astrainteractive.astralibs.skin.file

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.runTest
import ru.astrainteractive.astralibs.skin.api.fake.FakeCachedSkinRepository
import ru.astrainteractive.astralibs.skin.api.fake.FakeClock
import ru.astrainteractive.astralibs.skin.api.fake.FakeSkinSource
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.astralibs.skin.model.SkinNotFoundError
import ru.astrainteractive.astralibs.skin.model.SkinOwner
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

class OnDiskCachedSkinSourceTest {
    @Test
    fun GIVEN_cache_miss_WHEN_loaded_twice_across_instances_THEN_second_call_reads_from_repository(): TestResult {
        return runTest {
            val repository = FakeCachedSkinRepository()
            val clock = FakeClock()
            val firstDelegate = FakeSkinSource { _ -> Result.success(SKIN_A) }
            val secondDelegate = FakeSkinSource { _ -> Result.failure(SkinNotFoundError("should not run")) }
            val firstCache = OnDiskCachedSkinSource(
                delegate = firstDelegate,
                cachedSkinRepository = repository,
                clock = clock,
                ttl = 1.hours,
                maxConcurrentLoads = 4
            )
            val secondCache = OnDiskCachedSkinSource(
                delegate = secondDelegate,
                cachedSkinRepository = repository,
                clock = clock,
                ttl = 1.hours,
                maxConcurrentLoads = 4
            )

            val firstSkin = firstCache.loadSkin(OWNER_A).getOrThrow()
            val secondSkin = secondCache.loadSkin(OWNER_A).getOrThrow()

            assertEquals(SKIN_A, firstSkin)
            assertEquals(SKIN_A, secondSkin)
            assertEquals(1, firstDelegate.requestedOwners.size)
            assertEquals(0, secondDelegate.requestedOwners.size)
        }
    }

    @Test
    fun GIVEN_expired_entry_WHEN_delegate_succeeds_THEN_refreshes_and_persists_new_skin(): TestResult {
        return runTest {
            val repository = FakeCachedSkinRepository()
            val clock = FakeClock()
            var currentSkin: PlayerSkin = SKIN_A
            val delegate = FakeSkinSource { _ -> Result.success(currentSkin) }
            val cache = OnDiskCachedSkinSource(
                delegate = delegate,
                cachedSkinRepository = repository,
                clock = clock,
                ttl = 30.minutes,
                maxConcurrentLoads = 4
            )

            assertEquals(SKIN_A, cache.loadSkin(OWNER_A).getOrThrow())
            clock.advanceBy(31.minutes)
            currentSkin = SKIN_B

            val refreshed = cache.loadSkin(OWNER_A).getOrThrow()

            assertEquals(SKIN_B, refreshed)
            assertEquals(2, delegate.requestedOwners.size)
            assertEquals(SKIN_B, cache.loadSkin(OWNER_A).getOrThrow())
            assertEquals(2, delegate.requestedOwners.size)
        }
    }

    @Test
    fun GIVEN_expired_entry_WHEN_delegate_fails_THEN_returns_stale_skin(): TestResult {
        return runTest {
            val repository = FakeCachedSkinRepository()
            val clock = FakeClock()
            var shouldFail = false
            val delegate = FakeSkinSource { _ ->
                if (shouldFail) Result.failure(SkinNotFoundError("rate limited")) else Result.success(SKIN_A)
            }
            val cache = OnDiskCachedSkinSource(
                delegate = delegate,
                cachedSkinRepository = repository,
                clock = clock,
                ttl = 30.minutes,
                maxConcurrentLoads = 4
            )

            assertEquals(SKIN_A, cache.loadSkin(OWNER_A).getOrThrow())
            clock.advanceBy(31.minutes)
            shouldFail = true

            val staleFallback = cache.loadSkin(OWNER_A).getOrThrow()

            assertEquals(SKIN_A, staleFallback)
            assertEquals(2, delegate.requestedOwners.size)
        }
    }

    @Test
    fun GIVEN_cache_miss_WHEN_delegate_fails_THEN_returns_failure_without_saving(): TestResult {
        return runTest {
            val repository = FakeCachedSkinRepository()
            val delegate = FakeSkinSource { _ -> Result.failure(SkinNotFoundError("missing")) }
            val cache = OnDiskCachedSkinSource(
                delegate = delegate,
                cachedSkinRepository = repository,
                clock = FakeClock(),
                ttl = 1.hours,
                maxConcurrentLoads = 4
            )

            val loadResult = cache.loadSkin(OWNER_A)

            assertIs<SkinNotFoundError>(loadResult.exceptionOrNull())
            assertEquals(0, repository.saveCount)
        }
    }

    @Test
    fun GIVEN_max_concurrent_loads_one_WHEN_two_misses_run_concurrently_THEN_second_waits_for_permit(): TestResult {
        return runTest {
            val repository = FakeCachedSkinRepository()
            val firstStarted = CompletableDeferred<Unit>()
            val releaseFirst = CompletableDeferred<Unit>()
            val delegate = FakeSkinSource { owner ->
                if (owner.uuid == OWNER_A.uuid) {
                    firstStarted.complete(Unit)
                    releaseFirst.await()
                    Result.success(SKIN_A)
                } else {
                    Result.success(SKIN_B)
                }
            }
            val cache = OnDiskCachedSkinSource(
                delegate = delegate,
                cachedSkinRepository = repository,
                clock = FakeClock(),
                ttl = 1.hours,
                maxConcurrentLoads = 1
            )

            val first = async { cache.loadSkin(OWNER_A) }
            firstStarted.await()
            val second = async { cache.loadSkin(OWNER_B) }
            testScheduler.runCurrent()

            assertEquals(1, delegate.requestedOwners.size)
            releaseFirst.complete(Unit)

            assertEquals(SKIN_A, first.await().getOrThrow())
            assertEquals(SKIN_B, second.await().getOrThrow())
            assertEquals(2, delegate.requestedOwners.size)
        }
    }

    private companion object {
        val OWNER_A: SkinOwner = SkinOwner(
            uuid = UUID.fromString("11111111-1111-4111-8111-111111111111"),
            name = "Alice"
        )
        val OWNER_B: SkinOwner = SkinOwner(
            uuid = UUID.fromString("22222222-2222-4222-8222-222222222222"),
            name = "Bob"
        )
        val SKIN_A: PlayerSkin = PlayerSkin.Signed(value = "skin-a-value", signature = "skin-a-sig")
        val SKIN_B: PlayerSkin = PlayerSkin.Unsigned(value = "skin-b-value")
    }
}
