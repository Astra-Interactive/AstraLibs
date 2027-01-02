package ru.astrainteractive.astralibs.menu.slot

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.job
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import net.kyori.adventure.text.Component
import org.bukkit.Material
import org.bukkit.event.inventory.InventoryOpenEvent
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.ItemStack
import org.mockito.Mockito.mock
import org.mockito.Mockito.mockConstruction
import org.mockito.Mockito.`when`
import ru.astrainteractive.astralibs.menu.core.Menu
import ru.astrainteractive.astralibs.menu.fake.FakeLogger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalCoroutinesApi::class)
@Suppress("TestFunctionName")
class GuiLoadingIndicatorTest {

    private suspend inline fun withMockedItemStacks(block: suspend () -> Unit) {
        mockConstruction(ItemStack::class.java) { mockItem, context ->
            val material = context.arguments().firstOrNull() as? Material ?: Material.AIR
            `when`(mockItem.type).thenReturn(material)
        }.use { _ ->
            block()
        }
    }

    @Test
    fun GIVEN_non_positive_frame_delay_WHEN_created_THEN_logs_warning_and_does_not_throw(): TestResult = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val menuScope = SupervisorJob()
            .plus(dispatcher)
            .let(::CoroutineScope)
        val menu = TestMenu(menuScope = menuScope)
        val zeroLogger = FakeLogger()
        val negativeLogger = FakeLogger()

        GuiLoadingIndicator(
            menu = menu,
            titleProvider = { Component.text("Loading") },
            slotIndices = emptyList(),
            frameDelay = Duration.ZERO,
            logger = zeroLogger
        )
        GuiLoadingIndicator(
            menu = menu,
            titleProvider = { Component.text("Loading") },
            slotIndices = emptyList(),
            frameDelay = (-50).milliseconds,
            logger = negativeLogger
        )

        assertEquals(1, zeroLogger.warnings.size)
        assertTrue(zeroLogger.warnings.single().contains("frameDelay"))
        assertEquals(1, negativeLogger.warnings.size)
        assertTrue(negativeLogger.warnings.single().contains("frameDelay"))
        menuScope.cancel()
    }

    @Test
    fun GIVEN_active_indicator_WHEN_stop_called_THEN_cancels_child_coroutines(): TestResult = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val parentScope = SupervisorJob()
            .plus(dispatcher)
            .let(::CoroutineScope)
        val menu = TestMenu(menuScope = parentScope)
        val indicator = GuiLoadingIndicator(
            menu = menu,
            titleProvider = { Component.text("Loading") },
            slotIndices = listOf(0),
            materials = listOf(Material.WHITE_STAINED_GLASS_PANE, Material.BLUE_STAINED_GLASS_PANE),
            frameDelay = 100.milliseconds,
            parentScope = parentScope
        )

        withMockedItemStacks {
            indicator.display()
            runCurrent()
            assertEquals(1, parentScope.coroutineContext.job.children.count())
            assertTrue(parentScope.coroutineContext.job.children.single().children.any())

            indicator.stop()
            runCurrent()
            assertTrue(parentScope.coroutineContext.job.children.single().children.none())

            advanceTimeBy(500.milliseconds)
            runCurrent()
        }
        parentScope.cancel()
    }

    @Test
    fun GIVEN_active_indicator_WHEN_parent_scope_cancelled_THEN_cancels_animation_scope_and_children(): TestResult =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val parentScope = SupervisorJob()
                .plus(dispatcher)
                .let(::CoroutineScope)
            val menu = TestMenu(menuScope = parentScope)
            val indicator = GuiLoadingIndicator(
                menu = menu,
                titleProvider = { Component.text("Loading") },
                slotIndices = listOf(0),
                materials = listOf(Material.WHITE_STAINED_GLASS_PANE),
                frameDelay = 100.milliseconds,
                parentScope = parentScope
            )

            withMockedItemStacks {
                indicator.display()
                runCurrent()
                val childScopeJob = parentScope.coroutineContext.job.children.single()
                assertTrue(childScopeJob.isActive)

                parentScope.cancel()
                runCurrent()

                assertTrue(childScopeJob.isCancelled)
                assertTrue(childScopeJob.children.none())
            }
        }

    private class TestMenu(
        override val menuScope: CoroutineScope
    ) : Menu() {
        override val title: Component = Component.empty()
        override val childComponents: List<CoroutineScope> = emptyList()
        private val stubInventory: Inventory = mock(Inventory::class.java)

        override fun getInventory(): Inventory = stubInventory

        override fun onInventoryOpenEvent(e: InventoryOpenEvent) = Unit
    }
}
