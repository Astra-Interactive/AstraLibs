package ru.astrainteractive.astralibs.skin.menu

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import ru.astrainteractive.astralibs.skin.api.MenuSkinBinder
import ru.astrainteractive.astralibs.skin.api.SkinSource
import ru.astrainteractive.astralibs.skin.api.SkinSync
import ru.astrainteractive.astralibs.skin.api.fake.FakeClock
import ru.astrainteractive.astralibs.skin.api.fake.FakeOnlineSkinReader
import ru.astrainteractive.astralibs.skin.api.fake.FakeSkinErrorLogger
import ru.astrainteractive.astralibs.skin.api.fake.FakeSkinRepository
import ru.astrainteractive.astralibs.skin.api.fake.FakeSkinSlotPatcher
import ru.astrainteractive.astralibs.skin.api.fake.FakeSkinSource
import ru.astrainteractive.astralibs.skin.loader.DefaultSkinRepository
import ru.astrainteractive.astralibs.skin.loader.SkinWorkDispatcher
import ru.astrainteractive.astralibs.skin.loader.SkinWorkQueue
import ru.astrainteractive.astralibs.skin.memory.InMemorySkinCache
import ru.astrainteractive.astralibs.skin.memory.SkinInterner
import ru.astrainteractive.astralibs.skin.menu.fake.FakeMenu
import ru.astrainteractive.astralibs.skin.model.PlayerSkin
import ru.astrainteractive.astralibs.skin.model.SkinOwner
import ru.astrainteractive.astralibs.skin.model.SkinRepositoryConfig
import ru.astrainteractive.astralibs.skin.pipeline.SkinLookupPipeline
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultMenuSkinBinderTest {
    @Test
    fun GIVEN_all_slots_cached_WHEN_update_slots_called_THEN_zero_patches_and_cancels_pending(): TestResult {
        return runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val menuScope = CoroutineScope(SupervisorJob() + dispatcher)
            val menu = FakeMenu(menuScope)
            val slowOwner = createOwner("SlowPending")
            val queuedOwner = createOwner("QueuedPending")
            val cachedOwner1 = createOwner("Cached1")
            val cachedOwner2 = createOwner("Cached2")
            val slowGate = CompletableDeferred<Result<PlayerSkin?>>()
            val fastSource = FakeSkinSource()
            val networkSource = FakeSkinSource { owner ->
                if (owner.uuid == slowOwner.uuid) {
                    slowGate.await()
                } else {
                    Result.success(PlayerSkin(value = "skin-${owner.name}", signature = null))
                }
            }
            val repository = createRepository(
                ioDispatcher = dispatcher,
                fastSource = fastSource,
                networkSource = networkSource
            )
            val slotPatcher = FakeSkinSlotPatcher()
            val binder = DefaultMenuSkinBinder(skinRepository = repository, slotPatcher = slotPatcher)
            try {
                repository.put(cachedOwner1.uuid, PlayerSkin(value = "cached-1", signature = "sig-1"))
                repository.put(cachedOwner2.uuid, PlayerSkin(value = "cached-2", signature = "sig-2"))
                binder.attach(menu)
                runCurrent()

                binder.updateSlots(menu, mapOf(0 to slowOwner, 1 to queuedOwner))
                advanceUntilIdle()

                binder.updateSlots(menu, mapOf(0 to cachedOwner1, 1 to cachedOwner2))
                slowGate.complete(Result.success(PlayerSkin(value = "slow-skin", signature = null)))
                advanceUntilIdle()

                assertTrue(slotPatcher.patches.isEmpty())
                assertFalse(queuedOwner.uuid in networkSource.recordedUuids)
                assertFalse(cachedOwner1.uuid in fastSource.recordedUuids)
                assertFalse(cachedOwner2.uuid in fastSource.recordedUuids)
                assertFalse(cachedOwner1.uuid in networkSource.recordedUuids)
                assertFalse(cachedOwner2.uuid in networkSource.recordedUuids)
            } finally {
                menuScope.cancel()
                repository.lifecycle.onDisable()
                runCurrent()
            }
        }
    }

    @Test
    fun GIVEN_partial_cache_WHEN_revision_increments_THEN_patches_only_arrived_or_changed_slots(): TestResult {
        return runTest {
            val menuScope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
            val menu = FakeMenu(menuScope)
            val repository = FakeSkinRepository()
            val slotPatcher = FakeSkinSlotPatcher()
            val binder = DefaultMenuSkinBinder(skinRepository = repository, slotPatcher = slotPatcher)
            val ownerA = createOwner("OwnerA")
            val ownerB = createOwner("OwnerB")
            val ownerC = createOwner("OwnerC")
            val unrelatedOwner = createOwner("Unrelated")
            val initialSkinA = PlayerSkin(value = "skin-a-1", signature = "sig-a-1")
            val updatedSkinA = PlayerSkin(value = "skin-a-2", signature = "sig-a-2")
            val skinB = PlayerSkin(value = "skin-b", signature = "sig-b")
            try {
                repository.seedSkin(ownerA.uuid, initialSkinA)
                binder.attach(menu)
                runCurrent()

                binder.updateSlots(menu, mapOf(0 to ownerA, 1 to ownerB, 2 to ownerC))
                assertTrue(slotPatcher.patches.isEmpty())

                repository.put(ownerB.uuid, skinB)
                runCurrent()
                assertEquals(
                    listOf(FakeSkinSlotPatcher.RecordedPatch(slotIndex = 1, uuid = ownerB.uuid, skin = skinB)),
                    slotPatcher.patches
                )

                repository.put(unrelatedOwner.uuid, PlayerSkin(value = "unrelated", signature = null))
                runCurrent()
                assertEquals(1, slotPatcher.patches.size)

                repository.put(ownerA.uuid, updatedSkinA)
                runCurrent()
                assertEquals(
                    listOf(
                        FakeSkinSlotPatcher.RecordedPatch(slotIndex = 1, uuid = ownerB.uuid, skin = skinB),
                        FakeSkinSlotPatcher.RecordedPatch(slotIndex = 0, uuid = ownerA.uuid, skin = updatedSkinA)
                    ),
                    slotPatcher.patches
                )
            } finally {
                menuScope.cancel()
                runCurrent()
            }
        }
    }

    @Test
    fun GIVEN_bound_page_1_WHEN_switched_to_page_2_THEN_patches_only_new_page_slots(): TestResult {
        return runTest {
            val menuScope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
            val menu = FakeMenu(menuScope)
            val repository = FakeSkinRepository()
            val slotPatcher = FakeSkinSlotPatcher()
            val binder = DefaultMenuSkinBinder(skinRepository = repository, slotPatcher = slotPatcher)
            val page1Owner0 = createOwner("P1-0")
            val page1Owner1 = createOwner("P1-1")
            val page2Owner0 = createOwner("P2-0")
            val page2Owner1 = createOwner("P2-1")
            val page2Skin1 = PlayerSkin(value = "skin-p2-1", signature = "sig-p2-1")
            try {
                binder.attach(menu)
                runCurrent()

                binder.updateSlots(menu, mapOf(0 to page1Owner0, 1 to page1Owner1))
                binder.updateSlots(menu, mapOf(0 to page2Owner0, 1 to page2Owner1))

                repository.put(page1Owner0.uuid, PlayerSkin(value = "skin-p1-0", signature = null))
                repository.put(page1Owner1.uuid, PlayerSkin(value = "skin-p1-1", signature = null))
                runCurrent()
                assertTrue(slotPatcher.patches.isEmpty())

                repository.put(page2Owner1.uuid, page2Skin1)
                runCurrent()
                assertEquals(
                    listOf(
                        FakeSkinSlotPatcher.RecordedPatch(slotIndex = 1, uuid = page2Owner1.uuid, skin = page2Skin1)
                    ),
                    slotPatcher.patches
                )
            } finally {
                menuScope.cancel()
                runCurrent()
            }
        }
    }

    @Test
    fun GIVEN_attached_menu_WHEN_menu_scope_cancelled_THEN_cancels_pending_request(): TestResult {
        return runTest {
            val menuScope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
            val menu = FakeMenu(menuScope)
            val repository = FakeSkinRepository()
            val slotPatcher = FakeSkinSlotPatcher()
            val binder = DefaultMenuSkinBinder(skinRepository = repository, slotPatcher = slotPatcher)
            val owner = createOwner("ClosingOwner")
            try {
                binder.attach(menu)
                runCurrent()

                binder.updateSlots(menu, mapOf(0 to owner))
                assertTrue(repository.cancelledKeys.isEmpty())

                menuScope.cancel()
                runCurrent()
                assertEquals(listOf<Any>(binder), repository.cancelledKeys)

                repository.put(owner.uuid, PlayerSkin(value = "late-skin", signature = null))
                runCurrent()
                assertTrue(slotPatcher.patches.isEmpty())
            } finally {
                menuScope.cancel()
                runCurrent()
            }
        }
    }

    @Test
    fun GIVEN_skin_arrives_mid_render_WHEN_update_slots_called_THEN_slot_is_patched(): TestResult {
        return runTest {
            val menuScope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
            val menu = FakeMenu(menuScope)
            val repository = FakeSkinRepository()
            val slotPatcher = FakeSkinSlotPatcher()
            val binder = DefaultMenuSkinBinder(skinRepository = repository, slotPatcher = slotPatcher)
            val owner = createOwner("RaceOwner")
            val arrivedSkin = PlayerSkin(value = "arrived-value", signature = "arrived-sig")
            try {
                assertNull(binder.findCached(owner.uuid))
                repository.put(owner.uuid, arrivedSkin)

                binder.updateSlots(menu, mapOf(0 to owner))

                assertEquals(
                    listOf(FakeSkinSlotPatcher.RecordedPatch(slotIndex = 0, uuid = owner.uuid, skin = arrivedSkin)),
                    slotPatcher.patches
                )
            } finally {
                menuScope.cancel()
                runCurrent()
            }
        }
    }

    @Test
    fun GIVEN_skin_put_before_attach_starts_collecting_WHEN_collector_starts_THEN_slot_is_patched(): TestResult {
        return runTest {
            val menuScope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
            val menu = FakeMenu(menuScope)
            val repository = FakeSkinRepository()
            val slotPatcher = FakeSkinSlotPatcher()
            val binder = DefaultMenuSkinBinder(skinRepository = repository, slotPatcher = slotPatcher)
            val owner = createOwner("PreCollectOwner")
            val skin = PlayerSkin(value = "pre-collect-value", signature = "pre-collect-sig")
            try {
                binder.attach(menu)
                assertNull(binder.findCached(owner.uuid))
                binder.updateSlots(menu, mapOf(0 to owner))
                repository.put(owner.uuid, skin)
                assertTrue(slotPatcher.patches.isEmpty())

                runCurrent()

                assertEquals(
                    listOf(FakeSkinSlotPatcher.RecordedPatch(slotIndex = 0, uuid = owner.uuid, skin = skin)),
                    slotPatcher.patches
                )
            } finally {
                menuScope.cancel()
                runCurrent()
            }
        }
    }

    @Test
    fun GIVEN_unchanged_revision_WHEN_update_slots_called_THEN_skips_lookups_and_patches(): TestResult {
        return runTest {
            val menuScope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
            val menu = FakeMenu(menuScope)
            val repository = FakeSkinRepository()
            val slotPatcher = FakeSkinSlotPatcher()
            val binder = DefaultMenuSkinBinder(skinRepository = repository, slotPatcher = slotPatcher)
            val owner = createOwner("HotPathOwner")
            val cachedSkin = PlayerSkin(value = "hot-path-skin", signature = "hot-path-sig")
            try {
                repository.seedSkin(owner.uuid, cachedSkin)
                binder.attach(menu)
                runCurrent()

                assertEquals(cachedSkin, binder.findCached(owner.uuid))
                repository.clearRecorded()

                binder.updateSlots(menu, mapOf(0 to owner))

                assertTrue(repository.findCachedCalls.isEmpty())
                assertTrue(slotPatcher.patches.isEmpty())
            } finally {
                menuScope.cancel()
                runCurrent()
            }
        }
    }

    @Test
    fun GIVEN_menu_skin_binder_factory_WHEN_invoked_twice_THEN_returns_independent_binders(): TestResult {
        return runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val menuScope1 = CoroutineScope(SupervisorJob() + dispatcher)
            val menuScope2 = CoroutineScope(SupervisorJob() + dispatcher)
            val repository = FakeSkinRepository()
            val slotPatcher = FakeSkinSlotPatcher()
            val factory = MenuSkinBinder.Factory {
                DefaultMenuSkinBinder(skinRepository = repository, slotPatcher = slotPatcher)
            }
            val binder1 = factory()
            val binder2 = factory()
            val owner1 = createOwner("Menu1Owner")
            val owner2 = createOwner("Menu2Owner")
            val skin1 = PlayerSkin(value = "skin-1", signature = "sig-1")
            val updatedSkin2 = PlayerSkin(value = "skin-2-updated", signature = "sig-2-updated")
            val menu1 = FakeMenu(menuScope1)
            val menu2 = FakeMenu(menuScope2)
            try {
                assertNotSame(binder1, binder2)
                binder1.attach(menu1)
                binder2.attach(menu2)
                runCurrent()

                binder1.updateSlots(menu1, mapOf(0 to owner1))
                binder2.updateSlots(menu2, mapOf(1 to owner2))

                repository.put(owner1.uuid, skin1)
                runCurrent()
                assertEquals(
                    listOf(FakeSkinSlotPatcher.RecordedPatch(slotIndex = 0, uuid = owner1.uuid, skin = skin1)),
                    slotPatcher.patches
                )

                menuScope1.cancel()
                runCurrent()
                assertEquals(listOf<Any>(binder1), repository.cancelledKeys)

                repository.put(owner2.uuid, updatedSkin2)
                runCurrent()
                assertEquals(
                    FakeSkinSlotPatcher.RecordedPatch(slotIndex = 1, uuid = owner2.uuid, skin = updatedSkin2),
                    slotPatcher.patches.last()
                )
            } finally {
                menuScope1.cancel()
                menuScope2.cancel()
                runCurrent()
            }
        }
    }

    private fun createRepository(
        ioDispatcher: CoroutineDispatcher,
        fastSource: SkinSource,
        networkSource: SkinSource
    ): DefaultSkinRepository {
        val config = SkinRepositoryConfig.Default.copy(storageConcurrency = 1, networkConcurrency = 1)
        val clock = FakeClock()
        val cache = InMemorySkinCache(config = config, interner = SkinInterner())
        val queue = SkinWorkQueue()
        val revision = MutableStateFlow(0L)
        val pipeline = SkinLookupPipeline(
            fastSource = fastSource,
            networkSource = networkSource,
            onlineSkinReader = FakeOnlineSkinReader(),
            diskStore = null,
            cache = cache,
            config = config,
            clock = clock,
            errorLogger = FakeSkinErrorLogger()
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
            skinSync = SkinSync.Empty,
            diskStore = null,
            config = config,
            clock = clock,
            revisionFlow = revision
        )
    }

    private fun createOwner(name: String): SkinOwner {
        return SkinOwner(uuid = UUID.randomUUID(), name = name)
    }
}
