package ru.astrainteractive.astralibs.event

import io.papermc.paper.plugin.lifecycle.event.LifecycleEvent
import io.papermc.paper.plugin.lifecycle.event.LifecycleEventOwner
import io.papermc.paper.plugin.lifecycle.event.handler.LifecycleEventHandler
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEventType
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.isActive
import org.bukkit.plugin.Plugin

/**
 * Returns a cold [Flow] that emits each Paper [LifecycleEvent] of type [E] for [eventType].
 * Paper has no unregister API, so events fired after cancellation are ignored.
 */
public fun <E : LifecycleEvent> Plugin.flowLifecycleEvent(
    eventType: LifecycleEventType.Prioritizable<LifecycleEventOwner, E>
): Flow<E> = callbackFlow {
    val handler = LifecycleEventHandler<E> { event ->
        if (!isActive) return@LifecycleEventHandler
        trySend(event)
    }
    this@flowLifecycleEvent.lifecycleManager.registerEventHandler(eventType, handler)
    awaitClose {
        // Paper exposes no unregister API for lifecycle event handlers
    }
}.buffer(Channel.UNLIMITED)
