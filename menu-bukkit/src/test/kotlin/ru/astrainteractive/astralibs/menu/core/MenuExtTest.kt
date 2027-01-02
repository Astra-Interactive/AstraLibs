package ru.astrainteractive.astralibs.menu.core

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import net.kyori.adventure.text.Component
import org.bukkit.event.inventory.InventoryOpenEvent
import org.bukkit.inventory.Inventory
import ru.astrainteractive.astralibs.menu.paginator.api.DefaultPaginator
import java.lang.reflect.Proxy
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
@Suppress("TestFunctionName")
class MenuExtTest {

    @Test
    fun GIVEN_bound_paginator_WHEN_initial_value_only_THEN_render_not_called(): TestResult = runTest {
        val mainDispatcher = StandardTestDispatcher(testScheduler)
        val menuScope = CoroutineScope(SupervisorJob() + mainDispatcher)
        val menu = TestMenu(menuScope = menuScope)
        val paginator = DefaultPaginator(page = 0, maxItems = 20, maxItemsPerPage = 5)

        menu.bindPaginator(paginator = paginator, mainDispatcher = mainDispatcher)
        runCurrent()

        assertEquals(0, menu.renderCount)
        menuScope.cancel()
    }

    @Test
    fun GIVEN_bound_paginator_WHEN_page_changes_THEN_renders_on_main_dispatcher(): TestResult = runTest {
        val mainDispatcher = StandardTestDispatcher(testScheduler)
        val menuScope = CoroutineScope(SupervisorJob() + mainDispatcher)
        val menu = TestMenu(menuScope = menuScope)
        val paginator = DefaultPaginator(page = 0, maxItems = 20, maxItemsPerPage = 5)

        menu.bindPaginator(paginator = paginator, mainDispatcher = mainDispatcher)
        runCurrent()

        paginator.openPage(1)
        runCurrent()
        assertEquals(1, menu.renderCount)

        paginator.openPage(2)
        runCurrent()
        assertEquals(2, menu.renderCount)

        menuScope.cancel()
    }

    @Test
    fun GIVEN_bound_paginator_WHEN_menu_scope_cancelled_THEN_further_changes_do_not_render(): TestResult = runTest {
        val mainDispatcher = StandardTestDispatcher(testScheduler)
        val menuScope = CoroutineScope(SupervisorJob() + mainDispatcher)
        val menu = TestMenu(menuScope = menuScope)
        val paginator = DefaultPaginator(page = 0, maxItems = 20, maxItemsPerPage = 5)

        menu.bindPaginator(paginator = paginator, mainDispatcher = mainDispatcher)
        runCurrent()

        paginator.openPage(1)
        runCurrent()
        assertEquals(1, menu.renderCount)

        menuScope.cancel()
        paginator.openPage(2)
        runCurrent()

        assertEquals(1, menu.renderCount)
    }

    @Test
    fun GIVEN_bound_state_WHEN_emitted_THEN_invokes_on_each_state_and_render_on_main_dispatcher(): TestResult =
        runTest {
            val mainDispatcher = StandardTestDispatcher(testScheduler)
            val menuScope = CoroutineScope(SupervisorJob() + mainDispatcher)
            val menu = TestMenu(menuScope = menuScope)
            val stateFlow = MutableStateFlow(0)
            val observed = mutableListOf<Int>()

            menu.bindState(
                stateFlow = stateFlow,
                mainDispatcher = mainDispatcher,
                onEachState = { value -> observed += value },
            )
            runCurrent()

            assertEquals(listOf(0), observed)
            assertEquals(1, menu.renderCount)

            stateFlow.value = 1
            runCurrent()
            stateFlow.value = 2
            runCurrent()

            assertEquals(listOf(0, 1, 2), observed)
            assertEquals(3, menu.renderCount)

            menuScope.cancel()
        }

    @Test
    fun GIVEN_bound_state_WHEN_menu_scope_cancelled_THEN_stops_observing_and_rendering(): TestResult = runTest {
        val mainDispatcher = StandardTestDispatcher(testScheduler)
        val menuScope = CoroutineScope(SupervisorJob() + mainDispatcher)
        val menu = TestMenu(menuScope = menuScope)
        val stateFlow = MutableStateFlow("init")
        val observed = mutableListOf<String>()

        menu.bindState(
            stateFlow = stateFlow,
            mainDispatcher = mainDispatcher,
            onEachState = { value -> observed += value },
        )
        runCurrent()
        assertEquals(listOf("init"), observed)
        assertEquals(1, menu.renderCount)

        menuScope.cancel()
        stateFlow.value = "after_cancel"
        runCurrent()

        assertEquals(listOf("init"), observed)
        assertEquals(1, menu.renderCount)
    }

    private class TestMenu(
        override val menuScope: CoroutineScope,
    ) : Menu() {
        override val title: Component = Component.empty()
        override val childComponents: List<CoroutineScope> = emptyList()

        private val stubInventory: Inventory = Proxy.newProxyInstance(
            Inventory::class.java.classLoader,
            arrayOf(Inventory::class.java),
        ) { _, _, _ -> null } as Inventory

        var renderCount: Int = 0
            private set

        override fun getInventory(): Inventory = stubInventory

        override fun render() {
            renderCount += 1
        }

        override fun onInventoryOpenEvent(e: InventoryOpenEvent) = Unit
    }
}
