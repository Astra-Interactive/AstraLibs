package ru.astrainteractive.astralibs.callback

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.SendChannel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import net.fabricmc.fabric.api.event.Event

public fun <L : Any, E : Any> flowEvent(
    event: Event<L>,
    createListener: SendChannel<E>.() -> L
): Flow<E> = flow {
    val channel = Channel<E>(Channel.UNLIMITED)
    event.register(channel.createListener())
    emitAll(channel)
}
