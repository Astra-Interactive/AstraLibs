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
import org.bukkit.entity.Player
import org.bukkit.event.inventory.InventoryOpenEvent
import org.bukkit.inventory.Inventory
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import ru.astrainteractive.astralibs.menu.fake.FakeLogger
import ru.astrainteractive.astralibs.menu.paginator.api.DefaultPaginator
import ru.astrainteractive.astralibs.server.player.BukkitOnlineKPlayer
import ru.astrainteractive.astralibs.server.player.OnlineKPlayer
import java.lang.reflect.Proxy
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
@Suppress("TestFunctionName")
class MenuExtTest {

    @Test
    fun GIVEN_bound_paginator_WHEN_initial_value_only_THEN_render_not_called(): TestResult = runTest {
        val mainDispatcher = StandardTestDispatcher(testScheduler)
        val menuScope = SupervisorJob()
            .plus(mainDispatcher)
            .let(::CoroutineScope)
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
        val menuScope = SupervisorJob()
            .plus(mainDispatcher)
            .let(::CoroutineScope)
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
        val menuScope = SupervisorJob()
            .plus(mainDispatcher)
            .let(::CoroutineScope)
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
            val menuScope = SupervisorJob()
                .plus(mainDispatcher)
                .let(::CoroutineScope)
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
        val menuScope = SupervisorJob()
            .plus(mainDispatcher)
            .let(::CoroutineScope)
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

    @Test
    fun GIVEN_non_bukkit_online_player_WHEN_open_menu_called_THEN_logs_warning_and_skips_factory(): TestResult =
        runTest {
            val mainDispatcher = StandardTestDispatcher(testScheduler)
            val playerUuid = UUID.randomUUID()
            val nonBukkitPlayer = mock(OnlineKPlayer::class.java)
            `when`(nonBukkitPlayer.name).thenReturn("Alex")
            `when`(nonBukkitPlayer.uuid).thenReturn(playerUuid)
            val logger = FakeLogger()
            var factoryCalled = false

            nonBukkitPlayer.openMenu(
                scope = this,
                mainDispatcher = mainDispatcher,
                logger = logger
            ) { _ ->
                factoryCalled = true
                TestMenu(menuScope = this)
            }
            runCurrent()

            assertFalse(factoryCalled)
            assertEquals(1, logger.warnings.size)
            val warning = logger.warnings.single()
            assertTrue(warning.contains("#openMenu"))
            assertTrue(warning.contains("Alex"))
            assertTrue(warning.contains(playerUuid.toString()))
        }

    @Test
    fun GIVEN_offline_bukkit_player_WHEN_open_menu_called_THEN_logs_debug_and_skips_factory(): TestResult = runTest {
        val mainDispatcher = StandardTestDispatcher(testScheduler)
        val playerUuid = UUID.randomUUID()
        val bukkitPlayer = mock(Player::class.java)
        `when`(bukkitPlayer.isOnline).thenReturn(false)
        `when`(bukkitPlayer.name).thenReturn("Steve")
        `when`(bukkitPlayer.uniqueId).thenReturn(playerUuid)
        val onlinePlayer = BukkitOnlineKPlayer(bukkitPlayer)
        val logger = FakeLogger()
        var factoryCalled = false

        onlinePlayer.openMenu(
            scope = this,
            mainDispatcher = mainDispatcher,
            logger = logger
        ) { _ ->
            factoryCalled = true
            TestMenu(menuScope = this)
        }
        runCurrent()

        assertFalse(factoryCalled)
        assertTrue(logger.warnings.isEmpty())
        assertEquals(1, logger.debugMessages.size)
        val debugMessage = logger.debugMessages.single()
        assertTrue(debugMessage.contains("#openMenu"))
        assertTrue(debugMessage.contains("Steve"))
        assertTrue(debugMessage.contains(playerUuid.toString()))
    }

    @Test
    fun GIVEN_online_bukkit_player_WHEN_open_menu_called_THEN_opens_menu_inventory(): TestResult = runTest {
        val mainDispatcher = StandardTestDispatcher(testScheduler)
        val bukkitPlayer = mock(Player::class.java)
        `when`(bukkitPlayer.isOnline).thenReturn(true)
        val onlinePlayer = BukkitOnlineKPlayer(bukkitPlayer)
        val menuScope = SupervisorJob()
            .plus(mainDispatcher)
            .let(::CoroutineScope)
        val menu = TestMenu(menuScope = menuScope)
        val logger = FakeLogger()

        onlinePlayer.openMenu(
            scope = this,
            mainDispatcher = mainDispatcher,
            logger = logger
        ) { _ -> menu }
        runCurrent()

        verify(bukkitPlayer).openInventory(menu.inventory)
        assertTrue(logger.warnings.isEmpty())
        assertTrue(logger.debugMessages.isEmpty())
        menuScope.cancel()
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
