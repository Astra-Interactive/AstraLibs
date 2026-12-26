package ru.astrainteractive.astralibs.lifecycle

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents
import ru.astrainteractive.astralibs.callback.flowEvent
import ru.astrainteractive.astralibs.server.util.MinecraftUtil
import ru.astrainteractive.klibs.mikro.core.logging.Logger

public abstract class FabricLifecycleServer : Lifecycle, Logger {
    private val unconfinedScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    public val serverStartedEvent: Job = flowEvent(ServerLifecycleEvents.SERVER_STARTED) {
        ServerLifecycleEvents.ServerStarted { server -> trySend(server) }
    }
        .onEach { server ->
            MinecraftUtil.setServer(server)
            runCatching(::onEnable)
                .onFailure { throwable -> error(throwable) { "#serverStartedEvent ${throwable.localizedMessage}" } }
        }
        .launchIn(unconfinedScope)

    public val serverStoppingEvent: Job = flowEvent(ServerLifecycleEvents.SERVER_STOPPING) {
        ServerLifecycleEvents.ServerStopping { server -> trySend(server) }
    }
        .onEach {
            runCatching(::onDisable)
                .onFailure { throwable -> error(throwable) { "#serverStoppingEvent ${throwable.localizedMessage}" } }
        }
        .launchIn(unconfinedScope)
}
