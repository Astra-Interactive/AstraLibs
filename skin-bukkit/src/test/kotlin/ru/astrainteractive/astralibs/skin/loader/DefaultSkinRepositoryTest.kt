package ru.astrainteractive.astralibs.skin.loader

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import ru.astrainteractive.astralibs.skin.api.OnlineSkinReader
import ru.astrainteractive.astralibs.skin.api.SkinDiskStore
import ru.astrainteractive.astralibs.skin.api.SkinSource
import ru.astrainteractive.astralibs.skin.api.SkinSync
import ru.astrainteractive.astralibs.skin.api.fake.FakeClock
import ru.astrainteractive.astralibs.skin.api.fake.FakeOnlineSkinReader
import ru.astrainteractive.astralibs.skin.api.fake.FakeSkinDiskStore
import ru.astrainteractive.astralibs.skin.api.fake.FakeSkinErrorLogger
import ru.astrainteractive.astralibs.skin.api.fake.FakeSkinSource
import ru.astrainteractive.astralibs.skin.api.fake.FakeSkinSync
import ru.astrainteractive.astralibs.skin.memory.InMemorySkinCache
import ru.astrainteractive.astralibs.skin.memory.SkinInterner
import ru.astrainteractive.astralibs.skin.model.CachedSkin
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.astralibs.skin.model.SkinOwner
import ru.astrainteractive.astralibs.skin.model.SkinRepositoryConfig
import ru.astrainteractive.astralibs.skin.pipeline.SkinLookupPipeline
import java.io.IOException
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultSkinRepositoryTest {
    @Test
    fun GIVEN_online_or_l1_cached_skin_WHEN_queried_THEN_returns_without_sources_or_disk(): TestResult {
        return runTest {
            val onlineOwner = createOwner("OnlinePlayer")
            val cachedOwner = createOwner("CachedPlayer")
            val onlineSkin = PlayerSkin(value = "online-value", signature = "online-sig")
            val cachedSkin = PlayerSkin(value = "cached-value", signature = "cached-sig")
            val fastSource = FakeSkinSource()
            val networkSource = FakeSkinSource()
            val diskStore = FakeSkinDiskStore()
            val onlineReader = FakeOnlineSkinReader { uuid -> if (uuid == onlineOwner.uuid) onlineSkin else null }
            val repository = createRepository(
                ioDispatcher = StandardTestDispatcher(testScheduler),
                fastSource = fastSource,
                networkSource = networkSource,
                onlineSkinReader = onlineReader,
                diskStore = diskStore
            )
            try {
                repository.put(cachedOwner.uuid, cachedSkin)
                advanceUntilIdle()
                onlineReader.clearRecorded()
                diskStore.clearRecorded()

                assertEquals(onlineSkin, repository.findCached(onlineOwner.uuid))
                assertEquals(cachedSkin, repository.findCached(cachedOwner.uuid))
                repository.request(MENU_REQUEST_KEY, listOf(cachedOwner))
                advanceUntilIdle()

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
    fun GIVEN_disk_entries_WHEN_fresh_or_stale_requested_THEN_serves_disk_and_revalidates_stale(): TestResult {
        return runTest {
            val clock = FakeClock()
            val freshOwner = createOwner("FreshDisk")
            val staleOwner = createOwner("StaleDisk")
            val freshDiskSkin = PlayerSkin(value = "disk-fresh", signature = "sig-fresh")
            val staleDiskSkin = PlayerSkin(value = "disk-stale", signature = "sig-stale")
            val refreshedSkin = PlayerSkin(value = "network-fresh", signature = "sig-new")
            val refreshGate = CompletableDeferred<Result<PlayerSkin?>>()
            val fastSource = FakeSkinSource()
            val networkSource = FakeSkinSource { refreshGate.await() }
            val diskStore = FakeSkinDiskStore()
            diskStore.save(freshOwner.uuid, CachedSkin(skin = freshDiskSkin, updatedAt = clock.now()))
            diskStore.save(staleOwner.uuid, CachedSkin(skin = staleDiskSkin, updatedAt = clock.now() - 20.seconds))
            val repository = createRepository(
                ioDispatcher = StandardTestDispatcher(testScheduler),
                fastSource = fastSource,
                networkSource = networkSource,
                diskStore = diskStore,
                config = SkinRepositoryConfig.Default.copy(freshTtl = 10.seconds),
                clock = clock
            )
            try {
                repository.request("fresh-key", listOf(freshOwner))
                advanceUntilIdle()
                assertEquals(freshDiskSkin, repository.findCached(freshOwner.uuid))
                assertTrue(fastSource.recordedUuids.isEmpty())
                assertTrue(networkSource.recordedUuids.isEmpty())

                repository.request("stale-key", listOf(staleOwner))
                advanceUntilIdle()
                assertEquals(staleDiskSkin, repository.findCached(staleOwner.uuid))
                assertEquals(listOf(staleOwner.uuid), networkSource.recordedUuids)

                refreshGate.complete(Result.success(refreshedSkin))
                advanceUntilIdle()
                assertEquals(refreshedSkin, repository.findCached(staleOwner.uuid))
            } finally {
                repository.lifecycle.onDisable()
                runCurrent()
            }
        }
    }

    @Test
    fun GIVEN_fast_and_network_sources_WHEN_requested_THEN_fast_hit_skips_network_and_persists(): TestResult {
        return runTest {
            val fastOwner = createOwner("FastOwner")
            val slowOwner = createOwner("SlowOwner")
            val fastSkin = PlayerSkin(value = "fast-value", signature = "fast-sig")
            val networkSkin = PlayerSkin(value = "net-value", signature = "net-sig")
            val fastSource = FakeSkinSource { owner ->
                Result.success(if (owner.uuid == fastOwner.uuid) fastSkin else null)
            }
            val networkSource = FakeSkinSource { Result.success(networkSkin) }
            val diskStore = FakeSkinDiskStore()
            val repository = createRepository(
                ioDispatcher = StandardTestDispatcher(testScheduler),
                fastSource = fastSource,
                networkSource = networkSource,
                diskStore = diskStore
            )
            try {
                repository.request(MENU_REQUEST_KEY, listOf(fastOwner, slowOwner))
                advanceUntilIdle()

                assertEquals(fastSkin, repository.findCached(fastOwner.uuid))
                assertEquals(networkSkin, repository.findCached(slowOwner.uuid))
                assertEquals(listOf(slowOwner.uuid), networkSource.recordedUuids)
                assertEquals(fastSkin, diskStore.find(fastOwner.uuid)?.skin)
                assertEquals(networkSkin, diskStore.find(slowOwner.uuid)?.skin)
            } finally {
                repository.lifecycle.onDisable()
                runCurrent()
            }
        }
    }

    @Test
    fun GIVEN_miss_and_error_lookups_WHEN_retried_around_ttls_THEN_respects_miss_and_error_ttl(): TestResult {
        return runTest {
            val clock = FakeClock()
            val missingOwner = createOwner("MissingPlayer")
            val errorOwner = createOwner("ErrorPlayer")
            val recoveredSkin = PlayerSkin(value = "recovered", signature = "sig")
            val networkSource = FakeSkinSource { owner ->
                if (owner.uuid == errorOwner.uuid) Result.failure(RuntimeException("timeout")) else Result.success(null)
            }
            val repository = createRepository(
                ioDispatcher = StandardTestDispatcher(testScheduler),
                networkSource = networkSource,
                config = SkinRepositoryConfig.Default.copy(missTtl = 60.seconds, errorTtl = 15.seconds),
                clock = clock
            )
            try {
                repository.request("attempt-1", listOf(missingOwner, errorOwner))
                advanceUntilIdle()
                assertEquals(2, networkSource.recordedUuids.size)

                clock.advanceBy(14_999.milliseconds)
                repository.request("attempt-2", listOf(missingOwner, errorOwner))
                advanceUntilIdle()
                assertEquals(2, networkSource.recordedUuids.size)

                clock.advanceBy(1.milliseconds)
                networkSource.setHandler { Result.success(recoveredSkin) }
                repository.request("attempt-3", listOf(missingOwner, errorOwner))
                advanceUntilIdle()
                assertEquals(recoveredSkin, repository.findCached(errorOwner.uuid))
                assertNull(repository.findCached(missingOwner.uuid))

                clock.advanceBy(45.seconds)
                repository.request("attempt-4", listOf(missingOwner))
                advanceUntilIdle()
                assertEquals(recoveredSkin, repository.findCached(missingOwner.uuid))
            } finally {
                repository.lifecycle.onDisable()
                runCurrent()
            }
        }
    }

    @Test
    fun GIVEN_put_within_throttle_WHEN_persist_fails_or_repeats_THEN_rolls_back_and_throttles(): TestResult {
        return runTest {
            val clock = FakeClock()
            val uuid = UUID.randomUUID()
            val firstSkin = PlayerSkin(value = "throttle-1", signature = "sig-1")
            val changedSkin = PlayerSkin(value = "throttle-2", signature = "sig-2")
            val errorLogger = FakeSkinErrorLogger()
            val diskStore = FakeSkinDiskStore { _, _ -> throw IOException("disk full") }
            val repository = createRepository(
                ioDispatcher = StandardTestDispatcher(testScheduler),
                diskStore = diskStore,
                config = SkinRepositoryConfig.Default.copy(diskWriteThrottle = 5.minutes),
                clock = clock,
                errorLogger = errorLogger
            )
            try {
                repository.put(uuid, firstSkin)
                advanceUntilIdle()
                assertEquals(1, diskStore.saveCalls.size)
                assertEquals(listOf("diskSave"), errorLogger.errors.map(FakeSkinErrorLogger.RecordedError::context))

                diskStore.setSaveHandler(null)
                clock.advanceBy(1.seconds)
                repository.put(uuid, firstSkin)
                advanceUntilIdle()
                assertEquals(2, diskStore.saveCalls.size)

                clock.advanceBy(1.minutes)
                repository.put(uuid, firstSkin)
                advanceUntilIdle()
                assertEquals(2, diskStore.saveCalls.size)

                clock.advanceBy(4.minutes)
                repository.put(uuid, firstSkin)
                advanceUntilIdle()
                assertEquals(3, diskStore.saveCalls.size)

                clock.advanceBy(1.seconds)
                repository.put(uuid, changedSkin)
                advanceUntilIdle()
                assertEquals(4, diskStore.saveCalls.size)
                assertEquals(changedSkin, diskStore.find(uuid)?.skin)
            } finally {
                repository.lifecycle.onDisable()
                runCurrent()
            }
        }
    }

    @Test
    fun GIVEN_skin_sync_and_lifecycle_WHEN_toggled_and_updates_emitted_THEN_syncs_and_resumes(): TestResult {
        return runTest {
            val updates = listOf(
                UpdatedSkin(uuid = UUID.randomUUID(), skin = PlayerSkin(value = "sync-1", signature = "sig-1")),
                UpdatedSkin(uuid = UUID.randomUUID(), skin = PlayerSkin(value = "sync-2", signature = "sig-2"))
            )
            val ownerDisabled = createOwner("DisabledOwner")
            val ownerResumed = createOwner("ResumedOwner")
            val resumedSkin = PlayerSkin(value = "resumed-skin", signature = "resumed-sig")
            val diskStore = FakeSkinDiskStore()
            val networkSource = FakeSkinSource { Result.success(resumedSkin) }
            val skinSync = FakeSkinSync()
            val repository = createRepository(
                ioDispatcher = StandardTestDispatcher(testScheduler),
                networkSource = networkSource,
                diskStore = diskStore,
                skinSync = skinSync,
                config = SkinRepositoryConfig.Default.copy(maxDiskEntries = 42)
            )
            try {
                assertEquals(1, skinSync.bindCount)
                repository.lifecycle.onEnable()
                advanceUntilIdle()
                assertEquals(listOf(42), diskStore.pruneCalls)

                updates.forEach { update -> skinSync.emitUpdate(update.uuid, update.skin) }
                updates.forEach { update -> assertEquals(update.skin, repository.findCached(update.uuid)) }
                assertEquals(updates.size.toLong(), repository.revision.value)

                repository.lifecycle.onDisable()
                runCurrent()
                repository.request("ignored-req", listOf(ownerDisabled))
                repository.warmUp(listOf(ownerDisabled))
                advanceUntilIdle()
                assertTrue(networkSource.recordedUuids.isEmpty())

                repository.lifecycle.onEnable()
                repository.request("resumed-req", listOf(ownerResumed))
                advanceUntilIdle()
                assertEquals(resumedSkin, repository.findCached(ownerResumed.uuid))
                assertEquals(2, skinSync.enableCount)
                assertEquals(1, skinSync.disableCount)
            } finally {
                repository.lifecycle.onDisable()
                runCurrent()
            }
            assertEquals(2, skinSync.disableCount)
        }
    }

    @Test
    fun GIVEN_page_1_partial_l1_WHEN_switched_to_blocked_page_4_and_back_THEN_finishes_page_1(): TestResult {
        return runTest {
            val page1 = listOf(createOwner("P1-1"), createOwner("P1-2"), createOwner("P1-3"), createOwner("P1-4"))
            val page4 = listOf(createOwner("P4-1"), createOwner("P4-2"), createOwner("P4-3"))
            val skins = buildMap {
                (page1 + page4).forEach { owner ->
                    put(owner.uuid, PlayerSkin(value = "skin-${owner.name}", signature = "sig-${owner.name}"))
                }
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
                config = SkinRepositoryConfig.Default.copy(storageConcurrency = 1, networkConcurrency = 1)
            )
            try {
                repository.request(MENU_REQUEST_KEY, page1)
                advanceUntilIdle()

                repository.request(MENU_REQUEST_KEY, page4)
                page1SecondGate.complete(Result.success(skins.getValue(page1[1].uuid)))
                advanceUntilIdle()
                assertTrue(page4[0].uuid in networkSource.recordedUuids)

                repository.request(MENU_REQUEST_KEY, page1)
                advanceUntilIdle()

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
    fun GIVEN_live_put_during_network_lookup_WHEN_network_completes_stale_THEN_live_skin_preserved(): TestResult {
        return runTest {
            val owner = createOwner("LivePutOwner")
            val liveSkin = PlayerSkin(value = "live-skin", signature = "live-sig")
            val staleNetworkSkin = PlayerSkin(value = "stale-net-skin", signature = "stale-net-sig")
            val networkGate = CompletableDeferred<Result<PlayerSkin?>>()
            val networkSource = FakeSkinSource { networkGate.await() }
            val diskStore = FakeSkinDiskStore()
            val repository = createRepository(
                ioDispatcher = StandardTestDispatcher(testScheduler),
                networkSource = networkSource,
                diskStore = diskStore
            )
            try {
                repository.request(MENU_REQUEST_KEY, listOf(owner))
                advanceUntilIdle()
                assertEquals(listOf(owner.uuid), networkSource.recordedUuids)

                repository.put(owner.uuid, liveSkin)
                advanceUntilIdle()

                networkGate.complete(Result.success(staleNetworkSkin))
                advanceUntilIdle()

                assertEquals(liveSkin, repository.findCached(owner.uuid))
                assertEquals(liveSkin, diskStore.find(owner.uuid)?.skin)
            } finally {
                repository.lifecycle.onDisable()
                runCurrent()
            }
        }
    }

    @Test
    fun GIVEN_live_put_during_network_lookup_WHEN_network_fails_THEN_live_ttl_not_shortened(): TestResult {
        return runTest {
            val clock = FakeClock()
            val owner = createOwner("LiveTtlOwner")
            val liveSkin = PlayerSkin(value = "live-ttl-skin", signature = "live-ttl-sig")
            val networkGate = CompletableDeferred<Result<PlayerSkin?>>()
            val networkSource = FakeSkinSource { networkGate.await() }
            val repository = createRepository(
                ioDispatcher = StandardTestDispatcher(testScheduler),
                networkSource = networkSource,
                config = SkinRepositoryConfig.Default.copy(
                    freshTtl = 15.minutes,
                    missTtl = 60.seconds,
                    errorTtl = 15.seconds
                ),
                clock = clock
            )
            try {
                repository.request(MENU_REQUEST_KEY, listOf(owner))
                advanceUntilIdle()
                repository.put(owner.uuid, liveSkin)
                advanceUntilIdle()

                networkGate.complete(Result.failure(RuntimeException("network timeout")))
                advanceUntilIdle()

                clock.advanceBy(2.minutes)
                networkSource.clearRecorded()
                repository.request("retry-after-error", listOf(owner))
                advanceUntilIdle()

                assertEquals(liveSkin, repository.findCached(owner.uuid))
                assertTrue(networkSource.recordedUuids.isEmpty())
            } finally {
                repository.lifecycle.onDisable()
                runCurrent()
            }
        }
    }

    private fun createRepository(
        ioDispatcher: CoroutineDispatcher,
        fastSource: SkinSource = FakeSkinSource(),
        networkSource: SkinSource = FakeSkinSource(),
        onlineSkinReader: OnlineSkinReader = FakeOnlineSkinReader(),
        diskStore: SkinDiskStore? = null,
        skinSync: SkinSync = SkinSync.Empty,
        config: SkinRepositoryConfig = SkinRepositoryConfig.Default,
        clock: FakeClock = FakeClock(),
        errorLogger: FakeSkinErrorLogger = FakeSkinErrorLogger()
    ): DefaultSkinRepository {
        val cache = InMemorySkinCache(config = config, interner = SkinInterner())
        val queue = SkinWorkQueue()
        val revision = MutableStateFlow(0L)
        val pipeline = SkinLookupPipeline(
            fastSource = fastSource,
            networkSource = networkSource,
            onlineSkinReader = onlineSkinReader,
            diskStore = diskStore,
            cache = cache,
            config = config,
            clock = clock,
            errorLogger = errorLogger
        )
        val dispatcher = SkinWorkDispatcher(
            ioDispatcher = ioDispatcher,
            config = config,
            cache = cache,
            queue = queue,
            pipeline = pipeline,
            clock = clock,
            revision = revision
        )
        return DefaultSkinRepository(
            cache = cache,
            queue = queue,
            dispatcher = dispatcher,
            pipeline = pipeline,
            skinSync = skinSync,
            diskStore = diskStore,
            config = config,
            clock = clock,
            revisionFlow = revision
        )
    }

    private fun createOwner(name: String): SkinOwner = SkinOwner(uuid = UUID.randomUUID(), name = name)

    private data class UpdatedSkin(
        val uuid: UUID,
        val skin: PlayerSkin
    )

    private companion object {
        const val MENU_REQUEST_KEY: String = "menu-key"
    }
}
