package ru.astrainteractive.astralibs.command.registrar

import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import net.minecraft.commands.CommandSourceStack
import net.minecraftforge.event.RegisterCommandsEvent
import net.minecraftforge.server.ServerLifecycleHooks
import ru.astrainteractive.astralibs.command.api.registrar.CommandRegistrarContext
import ru.astrainteractive.astralibs.event.HIGHEST_PRIORITY
import ru.astrainteractive.astralibs.event.flowEvent

/**
 * Forge implementation of [CommandRegistrarContext] that registers Brigadier commands via
 * the Forge [RegisterCommandsEvent].
 *
 * The latest event is kept so a node handed over later - a feature enabled while the server runs -
 * reaches the dispatcher right away, and is re-applied every time the event fires again, which
 * covers both initial server start-up and `/reload` scenarios.
 *
 * @param mainScope Scope the event is shared in. Cancelling it stops feeding new events to nodes.
 */
public class ForgeCommandRegistrarContext(
    mainScope: CoroutineScope
) : CommandRegistrarContext {
    private val registeredDispatcher = flowEvent<RegisterCommandsEvent>(HIGHEST_PRIORITY)
        .map { event -> event.dispatcher }
        .stateIn(mainScope, SharingStarted.Eagerly, null)

    private fun findRunningDispatcher(): CommandDispatcher<CommandSourceStack>? {
        return ServerLifecycleHooks.getCurrentServer()?.commands?.dispatcher
    }

    /** A tree changed outside the event is missing from the trees players already hold. */
    private fun resendCommandTree(dispatcher: CommandDispatcher<CommandSourceStack>) {
        val server = ServerLifecycleHooks.getCurrentServer() ?: return
        if (server.commands.dispatcher !== dispatcher) return
        server.execute { server.playerList.players.forEach(server.commands::sendCommands) }
    }

    private fun unregister(node: LiteralArgumentBuilder<CommandSourceStack>) {
        setOfNotNull(registeredDispatcher.value, findRunningDispatcher())
            .filter { dispatcher -> dispatcher.removeCommand(node.literal) }
            .forEach(::resendCommandTree)
    }

    override fun registerWhenReady(
        node: LiteralArgumentBuilder<*>,
        scope: CoroutineScope
    ) {
        val platformNode = node as LiteralArgumentBuilder<CommandSourceStack>
        registeredDispatcher
            .onStart { emit(findRunningDispatcher()) }
            .filterNotNull()
            .distinctUntilChanged()
            .onEach { dispatcher ->
                dispatcher.register(platformNode)
                resendCommandTree(dispatcher)
            }
            .onCompletion { unregister(platformNode) }
            .launchIn(scope)
    }
}
