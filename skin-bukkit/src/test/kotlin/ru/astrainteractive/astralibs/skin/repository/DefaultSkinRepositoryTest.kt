package ru.astrainteractive.astralibs.skin.repository

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import ru.astrainteractive.astralibs.skin.api.OnlineSkinReader
import ru.astrainteractive.astralibs.skin.api.SkinDiskStore
import ru.astrainteractive.astralibs.skin.api.SkinSource
import ru.astrainteractive.astralibs.skin.api.SkinSync
import ru.astrainteractive.astralibs.skin.api.fake.FakeOnlineSkinReader
import ru.astrainteractive.astralibs.skin.api.fake.FakeSkinDiskStore
import ru.astrainteractive.astralibs.skin.api.fake.FakeSkinSource
import ru.astrainteractive.astralibs.skin.api.fake.FakeSkinSync
import ru.astrainteractive.astralibs.skin.model.CachedSkin
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.astralibs.skin.model.SkinOwner
import ru.astrainteractive.astralibs.skin.model.SkinRepositoryConfig
import ru.astrainteractive.astralibs.skin.storage.FileSkinDiskStore
import java.io.IOException
import java.nio.file.Files
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultSkinRepositoryTest {
    @Test
    fun GIVEN_online_player_skin_WHEN_find_cached_called_THEN_returns_without_sources_or_disk(): TestResult {
        return runTest {
            val owner = createOwner("OnlinePlayer")
            val onlineSkin = PlayerSkin(value = "online-value", signature = "online-sig")
            val onlineReader = FakeOnlineSkinReader { uuid -> if (uuid == owner.uuid) onlineSkin else null }
            val fastSource = FakeSkinSource()
            val networkSource = FakeSkinSource()
            val diskStore = FakeSkinDiskStore()
            val repository = createRepository(
                ioDispatcher = StandardTestDispatcher(testScheduler),
                fastSource = fastSource,
                networkSource = networkSource,
                onlineSkinReader = onlineReader,
                diskStore = diskStore
            )
            try {
                val cached = repository.findCached(owner.uuid)

                assertEquals(onlineSkin, cached)
                assertTrue(fastSource.recordedUuids.isEmpty())
                assertTrue(networkSource.recordedUuids.isEmpty())
                assertTrue(diskStore.findCalls.isEmpty())
                assertTrue(diskStore.saveCalls.isEmpty())
            } finally {
                repository.lifecycle.onDisable()
                runCurrent()
            }
        }
    }

    @Test
    fun GIVEN_fresh_l1_cache_WHEN_find_cached_and_request_called_THEN_zero_lookups_occur(): TestResult {
        return runTest {
            val owner = createOwner("CachedPlayer")
            val cachedSkin = PlayerSkin(value = "cached-value", signature = "cached-sig")
            val onlineReader = FakeOnlineSkinReader()
            val fastSource = FakeSkinSource()
            val networkSource = FakeSkinSource()
            val diskStore = FakeSkinDiskStore()
            val repository = createRepository(
                ioDispatcher = StandardTestDispatcher(testScheduler),
                fastSource = fastSource,
                networkSource = networkSource,
                onlineSkinReader = onlineReader,
                diskStore = diskStore
            )
            try {
                repository.put(owner.uuid, cachedSkin)
                advanceUntilIdle()
                onlineReader.clearRecorded()
                fastSource.clearRecorded()
                networkSource.clearRecorded()
                diskStore.clearRecorded()

                val found = repository.findCached(owner.uuid)
                repository.request(MENU_REQUEST_KEY, listOf(owner))
                advanceUntilIdle()

                assertEquals(cachedSkin, found)
                assertTrue(onlineReader.recordedUuids.isEmpty())
                assertTrue(fastSource.recordedUuids.isEmpty())
                assertTrue(networkSource.recordedUuids.isEmpty())
                assertTrue(diskStore.findCalls.isEmpty())
            } finally {
                repository.lifecycle.onDisable()
                runCurrent()
            }
        }
    }

    @Test
    fun GIVEN_stale_l1_skin_WHEN_requested_THEN_returns_stale_and_refreshes_in_background(): TestResult {
        return runTest {
            var nowMillis = INITIAL_TIME_MILLIS
            val owner = createOwner("StalePlayer")
            val staleSkin = PlayerSkin(value = "stale-value", signature = "stale-sig")
            val freshSkin = PlayerSkin(value = "fresh-value", signature = "fresh-sig")
            val refreshGate = CompletableDeferred<Result<PlayerSkin?>>()
            val networkSource = FakeSkinSource { refreshGate.await() }
            val repository = createRepository(
                ioDispatcher = StandardTestDispatcher(testScheduler),
                networkSource = networkSource,
                config = SkinRepositoryConfig(freshTtl = 10.seconds),
                clockMillis = { nowMillis }
            )
            try {
                repository.put(owner.uuid, staleSkin)
                val revisionAfterSeed = repository.revision.value
                nowMillis = INITIAL_TIME_MILLIS + 10_000L

                assertEquals(staleSkin, repository.findCached(owner.uuid))

                repository.request(MENU_REQUEST_KEY, listOf(owner))
                advanceUntilIdle()

                assertEquals(staleSkin, repository.findCached(owner.uuid))
                assertEquals(listOf(owner.uuid), networkSource.recordedUuids)

                refreshGate.complete(Result.success(freshSkin))
                advanceUntilIdle()

                assertEquals(freshSkin, repository.findCached(owner.uuid))
                assertEquals(revisionAfterSeed + 1L, repository.revision.value)
            } finally {
                repository.lifecycle.onDisable()
                runCurrent()
            }
        }
    }

    @Test
    fun GIVEN_stale_l1_skin_WHEN_swr_refresh_fails_THEN_preserves_stale_skin(): TestResult {
        return runTest {
            var nowMillis = INITIAL_TIME_MILLIS
            val owner = createOwner("StaleOnError")
            val staleSkin = PlayerSkin(value = "stale-error-value", signature = "stale-error-sig")
            val networkSource = FakeSkinSource { Result.failure(IllegalStateException("network down")) }
            val repository = createRepository(
                ioDispatcher = StandardTestDispatcher(testScheduler),
                networkSource = networkSource,
                config = SkinRepositoryConfig(freshTtl = 10.seconds),
                clockMillis = { nowMillis }
            )
            try {
                repository.put(owner.uuid, staleSkin)
                nowMillis = INITIAL_TIME_MILLIS + 10_000L

                repository.request(MENU_REQUEST_KEY, listOf(owner))
                advanceUntilIdle()

                assertEquals(listOf(owner.uuid), networkSource.recordedUuids)
                assertEquals(staleSkin, repository.findCached(owner.uuid))
            } finally {
                repository.lifecycle.onDisable()
                runCurrent()
            }
        }
    }

    @Test
    fun GIVEN_stale_l1_skin_WHEN_swr_refresh_returns_null_THEN_preserves_stale_skin(): TestResult {
        return runTest {
            var nowMillis = INITIAL_TIME_MILLIS
            val owner = createOwner("StaleOnNull")
            val staleSkin = PlayerSkin(value = "stale-null-value", signature = "stale-null-sig")
            val networkSource = FakeSkinSource { Result.success(null) }
            val repository = createRepository(
                ioDispatcher = StandardTestDispatcher(testScheduler),
                networkSource = networkSource,
                config = SkinRepositoryConfig(freshTtl = 10.seconds),
                clockMillis = { nowMillis }
            )
            try {
                repository.put(owner.uuid, staleSkin)
                nowMillis = INITIAL_TIME_MILLIS + 10_000L

                repository.request(MENU_REQUEST_KEY, listOf(owner))
                advanceUntilIdle()

                assertEquals(listOf(owner.uuid), networkSource.recordedUuids)
                assertEquals(staleSkin, repository.findCached(owner.uuid))
            } finally {
                repository.lifecycle.onDisable()
                runCurrent()
            }
        }
    }

    @Test
    fun GIVEN_not_found_lookup_WHEN_retried_around_miss_ttl_THEN_respects_miss_ttl(): TestResult {
        return runTest {
            var nowMillis = INITIAL_TIME_MILLIS
            val owner = createOwner("MissingPlayer")
            val foundSkin = PlayerSkin(value = "found-after-miss", signature = "sig")
            val networkSource = FakeSkinSource { Result.success(null) }
            val repository = createRepository(
                ioDispatcher = StandardTestDispatcher(testScheduler),
                networkSource = networkSource,
                config = SkinRepositoryConfig(freshTtl = 15.minutes, missTtl = 60.seconds, errorTtl = 15.seconds),
                clockMillis = { nowMillis }
            )
            try {
                repository.request("attempt-1", listOf(owner))
                advanceUntilIdle()
                assertEquals(1, networkSource.recordedUuids.size)
                assertNull(repository.findCached(owner.uuid))

                nowMillis = INITIAL_TIME_MILLIS + 59_999L
                repository.request("attempt-2", listOf(owner))
                advanceUntilIdle()
                assertEquals(1, networkSource.recordedUuids.size)

                nowMillis = INITIAL_TIME_MILLIS + 60_000L
                networkSource.setHandler { Result.success(foundSkin) }
                repository.request("attempt-3", listOf(owner))
                advanceUntilIdle()

                assertEquals(2, networkSource.recordedUuids.size)
                assertEquals(foundSkin, repository.findCached(owner.uuid))
            } finally {
                repository.lifecycle.onDisable()
                runCurrent()
            }
        }
    }

    @Test
    fun GIVEN_failed_lookup_WHEN_retried_around_error_ttl_THEN_respects_shorter_error_ttl(): TestResult {
        return runTest {
            var nowMillis = INITIAL_TIME_MILLIS
            val owner = createOwner("ErrorPlayer")
            val recoveredSkin = PlayerSkin(value = "recovered-value", signature = "recovered-sig")
            val networkSource = FakeSkinSource { Result.failure(RuntimeException("timeout")) }
            val repository = createRepository(
                ioDispatcher = StandardTestDispatcher(testScheduler),
                networkSource = networkSource,
                config = SkinRepositoryConfig(freshTtl = 15.minutes, missTtl = 60.seconds, errorTtl = 15.seconds),
                clockMillis = { nowMillis }
            )
            try {
                repository.request("attempt-1", listOf(owner))
                advanceUntilIdle()
                assertEquals(1, networkSource.recordedUuids.size)
                assertNull(repository.findCached(owner.uuid))

                nowMillis = INITIAL_TIME_MILLIS + 14_999L
                repository.request("attempt-2", listOf(owner))
                advanceUntilIdle()
                assertEquals(1, networkSource.recordedUuids.size)

                nowMillis = INITIAL_TIME_MILLIS + 15_000L
                networkSource.setHandler { Result.success(recoveredSkin) }
                repository.request("attempt-3", listOf(owner))
                advanceUntilIdle()

                assertEquals(2, networkSource.recordedUuids.size)
                assertEquals(recoveredSkin, repository.findCached(owner.uuid))
            } finally {
                repository.lifecycle.onDisable()
                runCurrent()
            }
        }
    }

    @Test
    fun GIVEN_page_1_partial_l1_WHEN_switched_to_blocked_page_4_and_back_THEN_finishes_page_1(): TestResult {
        return runTest {
            val page1 = listOf(createOwner("P1-1"), createOwner("P1-2"), createOwner("P1-3"), createOwner("P1-4"))
            val page4 = listOf(createOwner("P4-1"), createOwner("P4-2"), createOwner("P4-3"))
            val skins = (page1 + page4).associate { owner ->
                owner.uuid to PlayerSkin(value = "skin-${owner.name}", signature = "sig-${owner.name}")
            }
            val page1SecondGate = CompletableDeferred<Result<PlayerSkin?>>()
            val page4FirstGate = CompletableDeferred<Result<PlayerSkin?>>()
            val networkSource = FakeSkinSource { owner ->
                when (owner.uuid) {
                    page1[1].uuid -> page1SecondGate.await()
                    page4[0].uuid -> page4FirstGate.await()
                    else -> Result.success(skins[owner.uuid])
                }
            }
            val repository = createRepository(
                ioDispatcher = StandardTestDispatcher(testScheduler),
                networkSource = networkSource,
                config = SkinRepositoryConfig(storageConcurrency = 1, networkConcurrency = 1)
            )
            try {
                repository.request(MENU_REQUEST_KEY, page1)
                advanceUntilIdle()

                repository.request(MENU_REQUEST_KEY, page4)
                page1SecondGate.complete(Result.success(skins.getValue(page1[1].uuid)))
                advanceUntilIdle()

                assertEquals(skins[page1[0].uuid], repository.findCached(page1[0].uuid))
                assertEquals(skins[page1[1].uuid], repository.findCached(page1[1].uuid))
                assertNull(repository.findCached(page1[2].uuid))
                assertNull(repository.findCached(page1[3].uuid))
                assertTrue(page4[0].uuid in networkSource.recordedUuids)

                repository.request(MENU_REQUEST_KEY, page1)
                advanceUntilIdle()
                assertEquals(skins[page1[0].uuid], repository.findCached(page1[0].uuid))
                assertEquals(skins[page1[1].uuid], repository.findCached(page1[1].uuid))

                page4FirstGate.complete(Result.success(skins.getValue(page4[0].uuid)))
                advanceUntilIdle()

                page1.forEach { owner -> assertEquals(skins[owner.uuid], repository.findCached(owner.uuid)) }
                assertFalse(page4[1].uuid in networkSource.recordedUuids)
                assertFalse(page4[2].uuid in networkSource.recordedUuids)
                assertEquals(
                    listOf(page1[0].uuid, page1[1].uuid, page4[0].uuid, page1[2].uuid, page1[3].uuid),
                    networkSource.recordedUuids
                )
            } finally {
                repository.lifecycle.onDisable()
                runCurrent()
            }
        }
    }

    @Test
    fun GIVEN_older_request_queued_WHEN_newer_request_arrives_THEN_newer_owners_jump_ahead(): TestResult {
        return runTest {
            val page4First = createOwner("P4-1")
            val page4Second = createOwner("P4-2")
            val page1Third = createOwner("P1-3")
            val page1Fourth = createOwner("P1-4")
            val page4FirstGate = CompletableDeferred<Result<PlayerSkin?>>()
            val networkSource = FakeSkinSource { owner ->
                if (owner.uuid == page4First.uuid) {
                    page4FirstGate.await()
                } else {
                    Result.success(PlayerSkin(value = "skin-${owner.name}", signature = null))
                }
            }
            val repository = createRepository(
                ioDispatcher = StandardTestDispatcher(testScheduler),
                networkSource = networkSource,
                config = SkinRepositoryConfig(storageConcurrency = 1, networkConcurrency = 1)
            )
            try {
                repository.request("page-4", listOf(page4First, page4Second))
                advanceUntilIdle()

                repository.request("page-1", listOf(page1Third, page1Fourth))
                advanceUntilIdle()

                page4FirstGate.complete(Result.success(PlayerSkin(value = "skin-P4-1", signature = null)))
                advanceUntilIdle()

                assertEquals(
                    listOf(page4First.uuid, page1Third.uuid, page1Fourth.uuid, page4Second.uuid),
                    networkSource.recordedUuids
                )
            } finally {
                repository.lifecycle.onDisable()
                runCurrent()
            }
        }
    }

    @Test
    fun GIVEN_two_concurrent_requests_for_same_uuid_WHEN_in_flight_THEN_sources_called_once(): TestResult {
        return runTest {
            val owner = createOwner("SharedOwner")
            val expectedSkin = PlayerSkin(value = "shared-value", signature = "shared-sig")
            val networkGate = CompletableDeferred<Result<PlayerSkin?>>()
            val fastSource = FakeSkinSource()
            val networkSource = FakeSkinSource { networkGate.await() }
            val repository = createRepository(
                ioDispatcher = StandardTestDispatcher(testScheduler),
                fastSource = fastSource,
                networkSource = networkSource,
                config = SkinRepositoryConfig(storageConcurrency = 2, networkConcurrency = 2)
            )
            try {
                repository.request("menu-a", listOf(owner))
                advanceUntilIdle()

                repository.request("menu-b", listOf(owner))
                advanceUntilIdle()

                networkGate.complete(Result.success(expectedSkin))
                advanceUntilIdle()

                assertEquals(listOf(owner.uuid), fastSource.recordedUuids)
                assertEquals(listOf(owner.uuid), networkSource.recordedUuids)
                assertEquals(expectedSkin, repository.findCached(owner.uuid))
            } finally {
                repository.lifecycle.onDisable()
                runCurrent()
            }
        }
    }

    @Test
    fun GIVEN_shared_disk_store_from_repo_a_WHEN_repo_b_enables_and_warms_up_THEN_loads_only_requested_from_l2():
        TestResult {
        return runTest {
            val tempDir = Files.createTempDirectory("skin-repo-l2-warmup").toFile()
            val sharedDiskStore: SkinDiskStore = FileSkinDiskStore(tempDir)
            val dispatcher = StandardTestDispatcher(testScheduler)
            val ownerA = createOwner("RequestedOwner")
            val unrelatedOwner = createOwner("UnrelatedPluginOwner")
            val skinA = PlayerSkin(value = "l2-owner-a", signature = "sig-a")
            val unrelatedSkin = PlayerSkin(value = "l2-unrelated", signature = "sig-unrelated")
            val repoA = createRepository(ioDispatcher = dispatcher, diskStore = sharedDiskStore)
            val fastSourceB = FakeSkinSource()
            val networkSourceB = FakeSkinSource()
            val repoB = createRepository(
                ioDispatcher = dispatcher,
                fastSource = fastSourceB,
                networkSource = networkSourceB,
                diskStore = sharedDiskStore
            )
            try {
                repoA.put(ownerA.uuid, skinA)
                repoA.put(unrelatedOwner.uuid, unrelatedSkin)
                advanceUntilIdle()

                repoB.lifecycle.onEnable()
                advanceUntilIdle()

                assertNull(repoB.findCached(unrelatedOwner.uuid))
                assertNull(repoB.findCached(ownerA.uuid))

                repoB.warmUp(listOf(ownerA))
                advanceUntilIdle()

                assertEquals(skinA, repoB.findCached(ownerA.uuid))
                assertNull(repoB.findCached(unrelatedOwner.uuid))
                assertTrue(fastSourceB.recordedUuids.isEmpty())
                assertTrue(networkSourceB.recordedUuids.isEmpty())
            } finally {
                repoA.lifecycle.onDisable()
                repoB.lifecycle.onDisable()
                runCurrent()
                tempDir.deleteRecursively()
            }
        }
    }

    @Test
    fun GIVEN_repo_b_enabled_WHEN_repo_a_saves_and_repo_b_requests_THEN_resolves_from_l2(): TestResult {
        return runTest {
            val tempDir = Files.createTempDirectory("skin-repo-l2-runtime").toFile()
            val sharedDiskStore: SkinDiskStore = FileSkinDiskStore(tempDir)
            val dispatcher = StandardTestDispatcher(testScheduler)
            val owner = createOwner("CrossPluginRuntime")
            val expectedSkin = PlayerSkin(value = "l2-runtime-value", signature = "l2-runtime-sig")
            val repoA = createRepository(ioDispatcher = dispatcher, diskStore = sharedDiskStore)
            val fastSourceB = FakeSkinSource()
            val networkSourceB = FakeSkinSource()
            val repoB = createRepository(
                ioDispatcher = dispatcher,
                fastSource = fastSourceB,
                networkSource = networkSourceB,
                diskStore = sharedDiskStore
            )
            try {
                repoB.lifecycle.onEnable()
                advanceUntilIdle()
                assertNull(repoB.findCached(owner.uuid))

                repoA.put(owner.uuid, expectedSkin)
                advanceUntilIdle()

                repoB.request("menu-b", listOf(owner))
                advanceUntilIdle()

                assertEquals(expectedSkin, repoB.findCached(owner.uuid))
                assertEquals(1L, repoB.revision.value)
                assertTrue(fastSourceB.recordedUuids.isEmpty())
                assertTrue(networkSourceB.recordedUuids.isEmpty())
            } finally {
                repoA.lifecycle.onDisable()
                repoB.lifecycle.onDisable()
                runCurrent()
                tempDir.deleteRecursively()
            }
        }
    }

    @Test
    fun GIVEN_expired_negative_entry_with_newer_timestamp_WHEN_fresh_disk_skin_exists_THEN_disk_skin_is_loaded():
        TestResult {
        return runTest {
            var nowMillis = 1_005L
            val owner = createOwner("SkewedDiskPlayer")
            val diskSkin = PlayerSkin(value = "disk-skin-value", signature = "disk-skin-sig")
            val diskStore = FakeSkinDiskStore()
            val fastSource = FakeSkinSource { Result.success(null) }
            val networkSource = FakeSkinSource { Result.success(null) }
            val repository = createRepository(
                ioDispatcher = StandardTestDispatcher(testScheduler),
                fastSource = fastSource,
                networkSource = networkSource,
                diskStore = diskStore,
                config = SkinRepositoryConfig(freshTtl = 15.minutes, missTtl = 60.seconds, errorTtl = 15.seconds),
                clockMillis = { nowMillis }
            )
            try {
                repository.request("miss-attempt", listOf(owner))
                advanceUntilIdle()
                assertNull(repository.findCached(owner.uuid))
                fastSource.clearRecorded()
                networkSource.clearRecorded()

                diskStore.save(owner.uuid, CachedSkin(skin = diskSkin, updatedAtEpochMillis = 1_000L))
                nowMillis = 61_005L

                repository.request("disk-retry", listOf(owner))
                advanceUntilIdle()

                assertEquals(diskSkin, repository.findCached(owner.uuid))
                assertEquals(1L, repository.revision.value)
                assertTrue(fastSource.recordedUuids.isEmpty())
                assertTrue(networkSource.recordedUuids.isEmpty())
            } finally {
                repository.lifecycle.onDisable()
                runCurrent()
            }
        }
    }

    @Test
    fun GIVEN_repository_WHEN_put_called_THEN_updates_cache_immediately_and_increments_revision(): TestResult {
        return runTest {
            val uuid = UUID.randomUUID()
            val firstSkin = PlayerSkin(value = "skin-1", signature = "sig-1")
            val updatedSkin = PlayerSkin(value = "skin-2", signature = "sig-2")
            val repository = createRepository(ioDispatcher = StandardTestDispatcher(testScheduler))
            try {
                assertNull(repository.findCached(uuid))
                assertEquals(0L, repository.revision.value)

                repository.put(uuid, firstSkin)
                assertEquals(firstSkin, repository.findCached(uuid))
                assertEquals(1L, repository.revision.value)

                repository.put(uuid, updatedSkin)
                assertEquals(updatedSkin, repository.findCached(uuid))
                assertEquals(2L, repository.revision.value)
            } finally {
                repository.lifecycle.onDisable()
                runCurrent()
            }
        }
    }

    @Test
    fun GIVEN_same_skin_put_within_throttle_WHEN_elapsed_or_skin_changed_THEN_throttles_disk_saves(): TestResult {
        return runTest {
            var nowMillis = INITIAL_TIME_MILLIS
            val uuid = UUID.randomUUID()
            val firstSkin = PlayerSkin(value = "throttle-1", signature = "sig-1")
            val changedSkin = PlayerSkin(value = "throttle-2", signature = "sig-2")
            val diskStore = FakeSkinDiskStore()
            val repository = createRepository(
                ioDispatcher = StandardTestDispatcher(testScheduler),
                diskStore = diskStore,
                config = SkinRepositoryConfig(diskWriteThrottle = 5.minutes),
                clockMillis = { nowMillis }
            )
            try {
                repository.put(uuid, firstSkin)
                advanceUntilIdle()
                assertEquals(1, diskStore.saveCalls.size)

                nowMillis = INITIAL_TIME_MILLIS + 60_000L
                repository.put(uuid, firstSkin)
                advanceUntilIdle()
                assertEquals(1, diskStore.saveCalls.size)

                nowMillis = INITIAL_TIME_MILLIS + 300_000L
                repository.put(uuid, firstSkin)
                advanceUntilIdle()
                assertEquals(2, diskStore.saveCalls.size)

                nowMillis = INITIAL_TIME_MILLIS + 301_000L
                repository.put(uuid, changedSkin)
                advanceUntilIdle()
                assertEquals(3, diskStore.saveCalls.size)
                assertEquals(changedSkin, diskStore.find(uuid)?.skin)
            } finally {
                repository.lifecycle.onDisable()
                runCurrent()
            }
        }
    }

    @Test
    fun GIVEN_failed_disk_save_WHEN_same_skin_put_again_within_throttle_THEN_retries_and_persists(): TestResult {
        return runTest {
            var nowMillis = INITIAL_TIME_MILLIS
            val uuid = UUID.randomUUID()
            val skin = PlayerSkin(value = "retry-save", signature = "sig-retry")
            val diskStore = FakeSkinDiskStore { _, _ -> throw IOException("disk full") }
            val repository = createRepository(
                ioDispatcher = StandardTestDispatcher(testScheduler),
                diskStore = diskStore,
                config = SkinRepositoryConfig(diskWriteThrottle = 5.minutes),
                clockMillis = { nowMillis }
            )
            try {
                repository.put(uuid, skin)
                advanceUntilIdle()
                assertEquals(1, diskStore.saveCalls.size)
                assertNull(diskStore.find(uuid))

                diskStore.setSaveHandler(null)
                nowMillis = INITIAL_TIME_MILLIS + 1_000L
                repository.put(uuid, skin)
                advanceUntilIdle()

                assertEquals(2, diskStore.saveCalls.size)
                assertEquals(skin, diskStore.find(uuid)?.skin)
            } finally {
                repository.lifecycle.onDisable()
                runCurrent()
            }
        }
    }

    @Test
    fun GIVEN_online_player_not_in_l1_WHEN_request_called_THEN_persists_off_main_thread_without_sources(): TestResult {
        return runTest {
            val owner = createOwner("OnlineUncached")
            val onlineSkin = PlayerSkin(value = "online-l0-value", signature = "online-l0-sig")
            val onlineReader = FakeOnlineSkinReader { uuid -> if (uuid == owner.uuid) onlineSkin else null }
            val fastSource = FakeSkinSource()
            val networkSource = FakeSkinSource()
            val diskStore = FakeSkinDiskStore()
            val repository = createRepository(
                ioDispatcher = StandardTestDispatcher(testScheduler),
                fastSource = fastSource,
                networkSource = networkSource,
                onlineSkinReader = onlineReader,
                diskStore = diskStore
            )
            try {
                repository.request(MENU_REQUEST_KEY, listOf(owner))
                assertTrue(diskStore.saveCalls.isEmpty())

                advanceUntilIdle()

                assertEquals(listOf(owner.uuid), diskStore.saveCalls)
                assertEquals(onlineSkin, diskStore.find(owner.uuid)?.skin)
                assertEquals(onlineSkin, repository.findCached(owner.uuid))
                assertTrue(fastSource.recordedUuids.isEmpty())
                assertTrue(networkSource.recordedUuids.isEmpty())
            } finally {
                repository.lifecycle.onDisable()
                runCurrent()
            }
        }
    }

    @Test
    fun GIVEN_max_memory_entries_exceeded_WHEN_put_called_THEN_eviction_executes_off_main_thread(): TestResult {
        return runTest {
            var nowMillis = 1_000L
            val uuid1 = UUID.randomUUID()
            val uuid2 = UUID.randomUUID()
            val uuid3 = UUID.randomUUID()
            val skin1 = PlayerSkin(value = "evict-1", signature = null)
            val skin2 = PlayerSkin(value = "evict-2", signature = null)
            val skin3 = PlayerSkin(value = "evict-3", signature = null)
            val repository = createRepository(
                ioDispatcher = StandardTestDispatcher(testScheduler),
                config = SkinRepositoryConfig(maxMemoryEntries = 2, freshTtl = 15.minutes),
                clockMillis = { nowMillis }
            )
            try {
                repository.put(uuid1, skin1)
                advanceUntilIdle()
                nowMillis = 2_000L
                repository.put(uuid2, skin2)
                advanceUntilIdle()

                nowMillis = 3_000L
                repository.put(uuid3, skin3)

                assertEquals(skin1, repository.findCached(uuid1))
                assertEquals(skin2, repository.findCached(uuid2))
                assertEquals(skin3, repository.findCached(uuid3))

                advanceUntilIdle()

                assertNull(repository.findCached(uuid1))
                assertEquals(skin2, repository.findCached(uuid2))
                assertEquals(skin3, repository.findCached(uuid3))
            } finally {
                repository.lifecycle.onDisable()
                runCurrent()
            }
        }
    }

    @Test
    fun GIVEN_custom_skin_sync_WHEN_enabled_and_update_emitted_THEN_updates_cache_and_revision(): TestResult {
        return runTest {
            val uuid = UUID.randomUUID()
            val syncedSkin = PlayerSkin(value = "synced-value", signature = "synced-sig")
            val skinSync = FakeSkinSync()
            val repository = createRepository(
                ioDispatcher = StandardTestDispatcher(testScheduler),
                skinSync = skinSync
            )
            try {
                assertEquals(1, skinSync.bindCount)
                assertEquals(0, skinSync.enableCount)
                assertEquals(0, skinSync.disableCount)

                repository.lifecycle.onEnable()
                assertEquals(1, skinSync.enableCount)

                skinSync.emitUpdate(uuid, syncedSkin)
                assertEquals(syncedSkin, repository.findCached(uuid))
                assertEquals(1L, repository.revision.value)
            } finally {
                repository.lifecycle.onDisable()
                runCurrent()
            }
            assertEquals(1, skinSync.disableCount)
        }
    }

    private fun createRepository(
        ioDispatcher: CoroutineDispatcher,
        fastSource: SkinSource = FakeSkinSource(),
        networkSource: SkinSource = FakeSkinSource(),
        onlineSkinReader: OnlineSkinReader = FakeOnlineSkinReader(),
        diskStore: SkinDiskStore? = null,
        skinSync: SkinSync = SkinSync.Empty,
        config: SkinRepositoryConfig = SkinRepositoryConfig(),
        clockMillis: () -> Long = { INITIAL_TIME_MILLIS }
    ): DefaultSkinRepository {
        return DefaultSkinRepository(
            fastSource = fastSource,
            networkSource = networkSource,
            onlineSkinReader = onlineSkinReader,
            diskStore = diskStore,
            ioDispatcher = ioDispatcher,
            skinSync = skinSync,
            config = config,
            clockMillis = clockMillis
        )
    }

    private fun createOwner(name: String): SkinOwner {
        return SkinOwner(uuid = UUID.randomUUID(), name = name)
    }

    private companion object {
        const val INITIAL_TIME_MILLIS: Long = 1_000L
        const val MENU_REQUEST_KEY: String = "menu-key"
    }
}
