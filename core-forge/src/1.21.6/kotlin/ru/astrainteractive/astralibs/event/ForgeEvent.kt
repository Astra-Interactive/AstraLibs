package ru.astrainteractive.astralibs.event

import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import net.minecraftforge.eventbus.api.bus.EventBus
import net.minecraftforge.eventbus.api.listener.Priority
import net.minecraftforge.eventbus.internal.Event
import java.util.function.Consumer

internal const val HIGHEST_PRIORITY: Byte = Priority.HIGHEST

private fun <T : Any> ProducerScope<T>.createEventConsumer(): Consumer<T> {
    return Consumer { event ->
        launch { send(event) }
    }
}

public fun <T : Event> flowEvent(
    type: Class<T>,
    priority: Byte = Priority.NORMAL
): Flow<T> = callbackFlow {
    val eventBus = EventBus.create(type)
    val listener = eventBus.addListener(priority, createEventConsumer())
    awaitClose {
        eventBus.removeListener(listener)
    }
}

public inline fun <reified T : Event> flowEvent(
    priority: Byte = Priority.NORMAL
): Flow<T> = flowEvent(
    type = T::class.java,
    priority = priority
)
