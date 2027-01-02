package ru.astrainteractive.astralibs.skin.loader

import ru.astrainteractive.astralibs.skin.model.SkinOwner
import ru.astrainteractive.astralibs.skin.model.SkinWorkSignal
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SkinWorkQueueTest {
    @Test
    fun GIVEN_rapid_pagination_requests_WHEN_polling_storage_THEN_prioritizes_latest_page() {
        val queue = SkinWorkQueue()
        val p1a = createOwner("P1-A")
        val p1b = createOwner("P1-B")
        val p4a = createOwner("P4-A")
        val p4b = createOwner("P4-B")

        assertEquals(
            setOf(SkinWorkSignal.Storage),
            queue.enqueueRequest(MENU_KEY, mapOf(p1a.uuid to p1a, p1b.uuid to p1b))
        )
        val firstPolled = queue.pollNextStorageTask { false }
        assertEquals(p1a, firstPolled?.owner)

        queue.enqueueRequest(MENU_KEY, mapOf(p4a.uuid to p4a, p4b.uuid to p4b))
        val page4Polled = queue.pollNextStorageTask { false }
        assertEquals(p4a, page4Polled?.owner)

        queue.enqueueRequest(MENU_KEY, mapOf(p1b.uuid to p1b))
        val returnedPage1 = queue.pollNextStorageTask { false }
        assertEquals(p1b, returnedPage1?.owner)
        assertNull(queue.pollNextStorageTask { false })
    }

    @Test
    fun GIVEN_two_active_requests_WHEN_polling_storage_and_network_THEN_newer_generation_wins() {
        val queue = SkinWorkQueue()
        val oldOwner = createOwner("OldOwner")
        val newOwner = createOwner("NewOwner")

        queue.enqueueRequest("page-4", mapOf(oldOwner.uuid to oldOwner))
        val oldStorage = assertNotNull(queue.pollNextStorageTask { false })
        assertTrue(queue.handOffToNetwork(oldStorage, priorError = null))

        queue.enqueueRequest("page-1", mapOf(newOwner.uuid to newOwner))
        val newStorage = assertNotNull(queue.pollNextStorageTask { false })
        assertEquals(newOwner, newStorage.owner)
        assertTrue(queue.handOffToNetwork(newStorage, priorError = null))

        assertEquals(newOwner, queue.pollNextNetworkTask { false }?.owner)
        assertEquals(oldOwner, queue.pollNextNetworkTask { false }?.owner)
        assertNull(queue.pollNextNetworkTask { false })
    }

    @Test
    fun GIVEN_pending_network_tasks_WHEN_request_cancelled_THEN_prunes_orphans_and_keeps_shared() {
        val queue = SkinWorkQueue()
        val orphanOwner = createOwner("OrphanOwner")
        val sharedOwner = createOwner("SharedOwner")

        queue.enqueueRequest("menu-a", mapOf(orphanOwner.uuid to orphanOwner, sharedOwner.uuid to sharedOwner))
        val task1 = assertNotNull(queue.pollNextStorageTask { false })
        val task2 = assertNotNull(queue.pollNextStorageTask { false })
        assertTrue(queue.handOffToNetwork(task1, priorError = null))
        assertTrue(queue.handOffToNetwork(task2, priorError = null))

        queue.enqueueRequest("menu-b", mapOf(sharedOwner.uuid to sharedOwner))
        queue.cancelRequest("menu-a")

        val remainingNetwork = assertNotNull(queue.pollNextNetworkTask { false })
        assertEquals(sharedOwner, remainingNetwork.owner)
        assertEquals("menu-b", remainingNetwork.requestKey)
        assertNull(queue.pollNextNetworkTask { false })

        queue.enqueueRequest("menu-c", mapOf(orphanOwner.uuid to orphanOwner))
        assertEquals(orphanOwner, queue.pollNextStorageTask { false }?.owner)
    }

    @Test
    fun GIVEN_pending_warmup_network_task_WHEN_active_request_overlaps_THEN_promotes_and_signals_network() {
        val queue = SkinWorkQueue()
        val otherWarmUp = createOwner("WarmOther")
        val promotedOwner = createOwner("PromotedOwner")

        assertTrue(queue.enqueueWarmUp(listOf(otherWarmUp, promotedOwner)))
        val warmTask1 = assertNotNull(queue.pollNextStorageTask { false })
        val warmTask2 = assertNotNull(queue.pollNextStorageTask { false })
        assertTrue(queue.handOffToNetwork(warmTask1, priorError = null))
        assertTrue(queue.handOffToNetwork(warmTask2, priorError = null))

        val signals = queue.enqueueRequest(MENU_KEY, mapOf(promotedOwner.uuid to promotedOwner))
        assertEquals(setOf(SkinWorkSignal.Storage, SkinWorkSignal.Network), signals)

        val firstNetwork = assertNotNull(queue.pollNextNetworkTask { false })
        val secondNetwork = assertNotNull(queue.pollNextNetworkTask { false })
        assertEquals(promotedOwner, firstNetwork.owner)
        assertEquals(MENU_KEY, firstNetwork.requestKey)
        assertEquals(otherWarmUp, secondNetwork.owner)
        assertNull(secondNetwork.requestKey)
    }

    @Test
    fun GIVEN_warmup_and_active_requests_WHEN_polling_THEN_active_always_precedes_warmup() {
        val queue = SkinWorkQueue()
        val warm1 = createOwner("Warm-1")
        val warm2 = createOwner("Warm-2")
        val active = createOwner("Active-1")

        assertTrue(queue.enqueueWarmUp(listOf(warm1, warm2)))
        queue.enqueueRequest(MENU_KEY, mapOf(active.uuid to active))

        assertEquals(active, queue.pollNextStorageTask { false }?.owner)
        assertEquals(warm1, queue.pollNextStorageTask { false }?.owner)
        assertEquals(warm2, queue.pollNextStorageTask { false }?.owner)
        assertNull(queue.pollNextStorageTask { false })
    }

    @Test
    fun GIVEN_owner_in_flight_WHEN_requested_again_or_warmed_up_THEN_deduplicates_single_flight() {
        val queue = SkinWorkQueue()
        val sharedOwner = createOwner("InFlightOwner")

        queue.enqueueRequest("menu-a", mapOf(sharedOwner.uuid to sharedOwner))
        val inFlightTask = assertNotNull(queue.pollNextStorageTask { false })
        assertEquals(sharedOwner, inFlightTask.owner)

        queue.enqueueRequest("menu-b", mapOf(sharedOwner.uuid to sharedOwner))
        assertFalse(queue.enqueueWarmUp(listOf(sharedOwner)))
        assertNull(queue.pollNextStorageTask { false })
    }

    @Test
    fun GIVEN_active_tasks_WHEN_complete_task_called_THEN_clears_finished_owners_and_retries_aborted() {
        val queue = SkinWorkQueue()
        val firstOwner = createOwner("FirstOwner")
        val secondOwner = createOwner("SecondOwner")

        queue.enqueueRequest(MENU_KEY, mapOf(firstOwner.uuid to firstOwner, secondOwner.uuid to secondOwner))
        val firstTask = assertNotNull(queue.pollNextStorageTask { false })
        assertEquals(firstOwner, firstTask.owner)

        assertTrue(queue.completeTask(firstOwner.uuid, completedNormally = false))
        assertEquals(firstOwner, queue.pollNextStorageTask { false }?.owner)

        assertTrue(queue.completeTask(firstOwner.uuid, completedNormally = true))
        val secondTask = assertNotNull(queue.pollNextStorageTask { false })
        assertEquals(secondOwner, secondTask.owner)

        assertFalse(queue.completeTask(secondOwner.uuid, completedNormally = true))
        assertNull(queue.pollNextStorageTask { false })
    }

    @Test
    fun GIVEN_warmup_head_in_flight_WHEN_polling_storage_THEN_in_flight_warmup_owner_is_retained() {
        val queue = SkinWorkQueue()
        val ownerA = createOwner("WarmUpHead")
        val ownerB = createOwner("WarmUpSecond")

        assertTrue(queue.enqueueWarmUp(listOf(ownerA, ownerB)))
        queue.enqueueRequest(MENU_KEY, mapOf(ownerA.uuid to ownerA))

        val activeTask = assertNotNull(queue.pollNextStorageTask { false })
        assertEquals(ownerA, activeTask.owner)
        assertEquals(MENU_KEY, activeTask.requestKey)

        val secondTask = assertNotNull(queue.pollNextStorageTask { false })
        assertEquals(ownerB, secondTask.owner)
        assertNull(secondTask.requestKey)

        queue.cancelRequest(MENU_KEY)
        assertTrue(queue.completeTask(ownerA.uuid, completedNormally = false))

        val retainedWarmUp = assertNotNull(queue.pollNextStorageTask { false })
        assertEquals(ownerA, retainedWarmUp.owner)
        assertNull(retainedWarmUp.requestKey)
        assertNull(queue.pollNextStorageTask { false })
    }

    private fun createOwner(name: String): SkinOwner {
        return SkinOwner(uuid = UUID.randomUUID(), name = name)
    }

    private companion object {
        const val MENU_KEY: String = "menu-key"
    }
}
