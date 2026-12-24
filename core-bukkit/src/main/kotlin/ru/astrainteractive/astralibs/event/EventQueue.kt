package ru.astrainteractive.astralibs.event

import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.suspendCancellableCoroutine
import org.bukkit.event.Event
import ru.astrainteractive.klibs.mikro.core.util.tryCast
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.ContinuationInterceptor
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.resume

internal class EventQueue(private val receiverContext: CoroutineContext) {
    private val dispatcher = receiverContext[ContinuationInterceptor]?.tryCast<CoroutineDispatcher>()
    private val pendingEvents = ConcurrentLinkedQueue<Event>()
    private val idleReceiver = AtomicReference<CancellableContinuation<Unit>?>(null)

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun resumeReceiver() {
        val continuation = idleReceiver.getAndSet(null) ?: return
        if (dispatcher == null) return continuation.resume(Unit)
        with(continuation) { dispatcher.resumeUndispatched(Unit) }
    }

    fun send(event: Event) {
        pendingEvents.add(event)
        if (dispatcher != null && dispatcher.isDispatchNeeded(receiverContext)) {
            dispatcher.dispatch(receiverContext, ::resumeReceiver)
        } else {
            resumeReceiver()
        }
    }

    suspend fun receive(): Event {
        while (true) {
            pendingEvents.poll()?.let { event -> return event }
            suspendCancellableCoroutine { continuation ->
                idleReceiver.set(continuation)
                if (pendingEvents.isNotEmpty()) resumeReceiver()
            }
        }
    }
}
