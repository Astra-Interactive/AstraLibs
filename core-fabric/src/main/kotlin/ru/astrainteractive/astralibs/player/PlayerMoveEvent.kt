package ru.astrainteractive.astralibs.player

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents
import net.minecraft.world.entity.player.Player
import ru.astrainteractive.astralibs.callback.flowEvent
import ru.astrainteractive.astralibs.server.location.KLocation
import ru.astrainteractive.astralibs.server.util.findKLocation
import java.util.UUID

public class PlayerMoveEvent(
    public val oldKLocation: KLocation,
    public val newKLocation: KLocation,
    public val player: Player
)

public fun playerMoveFlowEvent(): Flow<PlayerMoveEvent> = flow {
    val locations = HashMap<UUID, KLocation>()
    flowEvent(ServerTickEvents.END_SERVER_TICK) {
        ServerTickEvents.EndTick { server -> trySend(server.playerList.players.toList()) }
    }.collect { players ->
        locations.keys.retainAll(players.map(Player::getUUID).toSet())
        players.forEach { player ->
            val location = player.findKLocation() ?: return@forEach
            val event = PlayerMoveEvent(
                oldKLocation = locations[player.uuid] ?: location,
                newKLocation = location,
                player = player
            )
            emit(event)
            locations[player.uuid] = player.findKLocation() ?: location
        }
    }
}
