package ru.astrainteractive.astralibs.menu.core

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.bukkit.entity.Player
import org.bukkit.inventory.InventoryHolder
import ru.astrainteractive.astralibs.menu.paginator.api.Paginator
import ru.astrainteractive.astralibs.server.player.BukkitOnlineKPlayer
import ru.astrainteractive.astralibs.server.player.OnlineKPlayer
import ru.astrainteractive.klibs.mikro.core.logging.Logger
import ru.astrainteractive.klibs.mikro.core.logging.StubLogger
import ru.astrainteractive.klibs.mikro.core.util.tryCast

/**
 * Collects [paginator] updates in [Menu.menuScope] and re-renders the menu on [mainDispatcher].
 * Skips the initial snapshot because menus perform their initial render on open.
 */
public fun Menu.bindPaginator(
    paginator: Paginator,
    mainDispatcher: CoroutineDispatcher
): Job = paginator.paginatorContextStateFlow
    .drop(1)
    .onEach { _ ->
        withContext(mainDispatcher) {
            render()
        }
    }
    .launchIn(menuScope)

/**
 * Collects [stateFlow] emissions in [Menu.menuScope], invoking [onEachState] and [Menu.render] on [mainDispatcher].
 */
public fun <T> Menu.bindState(
    stateFlow: Flow<T>,
    mainDispatcher: CoroutineDispatcher,
    onEachState: (T) -> Unit = {}
): Job = stateFlow
    .onEach { state ->
        withContext(mainDispatcher) {
            onEachState(state)
            render()
        }
    }
    .launchIn(menuScope)

/**
 * Opens a Bukkit inventory for this player on [mainDispatcher] if the player is a still-online Bukkit player.
 */
public fun OnlineKPlayer.openMenu(
    scope: CoroutineScope,
    mainDispatcher: CoroutineDispatcher,
    logger: Logger = StubLogger,
    menuFactory: (Player) -> InventoryHolder
): Job = scope.launch(mainDispatcher) {
    val player = this@openMenu.tryCast<BukkitOnlineKPlayer>()?.instance
    if (player == null) {
        logger.warn {
            "#openMenu expected BukkitOnlineKPlayer for '$name' ($uuid), got ${this@openMenu::class.qualifiedName}"
        }
        return@launch
    }
    if (!player.isOnline) {
        logger.debug { "#openMenu skipped for offline player '$name' ($uuid)" }
        return@launch
    }
    val menu = menuFactory(player)
    player.openInventory(menu.inventory)
}
