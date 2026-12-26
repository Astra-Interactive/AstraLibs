package ru.astrainteractive.astralibs.event

import com.google.common.cache.CacheBuilder
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onEach
import net.minecraft.world.entity.player.Player
import net.minecraftforge.event.TickEvent
import ru.astrainteractive.astralibs.server.location.KLocation
import ru.astrainteractive.astralibs.server.util.findKLocation
import ru.astrainteractive.klibs.mikro.core.util.tryCast
import java.util.UUID
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toJavaDuration

/**
 * Player movement event synthesised from [TickEvent.PlayerTickEvent] snapshots, emitted by [playerMoveFlowEvent].
 *
 * @param oldKLocation Position at the previous tick.
 * @param newKLocation Position at the current tick.
 */
public class PlayerMoveEvent(
    public val instance: TickEvent.PlayerTickEvent,
    public val oldKLocation: KLocation,
    public val newKLocation: KLocation,
    public val player: Player
)

/** Cold [Flow] that emits a [PlayerMoveEvent] on each tick-end position snapshot per player. */
public fun playerMoveFlowEvent(): Flow<PlayerMoveEvent> = flow {
    val cache = CacheBuilder<UUID, KLocation>.newBuilder()
        .expireAfterAccess(10.seconds.toJavaDuration())
        .build<UUID, KLocation>()
    flowEvent<TickEvent.PlayerTickEvent.Post>()
        .onEach { event ->
            val player = event.player.tryCast<Player>() ?: return@onEach
            val kLocation = event.player.findKLocation() ?: return@onEach
            val cachedLocation = cache.get(event.player.uuid) {
                kLocation
            }
            val moveEvent = PlayerMoveEvent(
                instance = event,
                oldKLocation = cachedLocation,
                newKLocation = kLocation,
                player = player
            )
            emit(moveEvent)
        }.collect()
}
