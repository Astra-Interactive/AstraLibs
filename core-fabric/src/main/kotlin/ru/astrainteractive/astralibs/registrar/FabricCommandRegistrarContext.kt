package ru.astrainteractive.astralibs.registrar

import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents
import net.minecraft.commands.CommandSourceStack
import net.minecraft.server.MinecraftServer
import ru.astrainteractive.astralibs.callback.flowEvent
import ru.astrainteractive.astralibs.command.api.registrar.CommandRegistrarContext
import ru.astrainteractive.astralibs.command.registrar.removeCommand

public class FabricCommandRegistrarContext(
    mainScope: CoroutineScope
) : CommandRegistrarContext {
    private val startedServer = flowEvent(ServerLifecycleEvents.SERVER_STARTED) {
        ServerLifecycleEvents.ServerStarted { server -> trySend(server) }
    }

    private val stoppedServer = flowEvent(ServerLifecycleEvents.SERVER_STOPPED) {
        ServerLifecycleEvents.ServerStopped { server -> trySend(server) }
    }

    private val runningServer = merge(startedServer, stoppedServer.map { null })
        .stateIn(mainScope, SharingStarted.Eagerly, null)

    private val reloadedDispatcher = flowEvent(ServerLifecycleEvents.END_DATA_PACK_RELOAD) {
        ServerLifecycleEvents.EndDataPackReload { server, _, _ -> trySend(server) }
    }
        .onEach { server -> server.sendCommandTree() }
        .map { server -> server.commands.dispatcher }

    private val registeredDispatcher = flowEvent(CommandRegistrationCallback.EVENT) {
        CommandRegistrationCallback { dispatcher, _, _ -> trySend(dispatcher) }
    }

    private val currentDispatcher = merge(registeredDispatcher, reloadedDispatcher)
        .stateIn(mainScope, SharingStarted.Eagerly, null)

    private fun MinecraftServer.sendCommandTree() {
        execute { playerList.players.forEach(commands::sendCommands) }
    }

    private fun resendCommandTree(dispatcher: CommandDispatcher<CommandSourceStack>) {
        runningServer.value
            ?.takeIf { server -> server.commands.dispatcher === dispatcher }
            ?.sendCommandTree()
    }

    private fun unregister(node: LiteralArgumentBuilder<CommandSourceStack>) {
        setOfNotNull(currentDispatcher.value, runningServer.value?.commands?.dispatcher)
            .filter { dispatcher -> dispatcher.removeCommand(node.literal) }
            .forEach(::resendCommandTree)
    }

    override fun registerWhenReady(
        node: LiteralArgumentBuilder<*>,
        scope: CoroutineScope
    ) {
        val platformNode = node as LiteralArgumentBuilder<CommandSourceStack>
        currentDispatcher
            .filterNotNull()
            .onEach { dispatcher ->
                dispatcher.register(platformNode)
                resendCommandTree(dispatcher)
            }
            .onCompletion { unregister(platformNode) }
            .launchIn(scope)
    }
}
