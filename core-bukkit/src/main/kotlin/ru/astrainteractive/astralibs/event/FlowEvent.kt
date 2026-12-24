package ru.astrainteractive.astralibs.event

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import org.bukkit.event.Event
import org.bukkit.event.EventPriority
import org.bukkit.plugin.EventExecutor
import org.bukkit.plugin.Plugin

/**
 * Returns a cold [Flow] that emits every Bukkit [Event] of type [T].
 * The listener is registered on collection and unregistered on cancellation.
 *
 * A collector whose dispatcher runs on the thread that fires the event, such as the Bukkit main dispatcher,
 * runs up to its first suspension before `callEvent` returns, so until then it can cancel or change the event.
 * Events fired while the collector is suspended, or by the collector itself while it handles another event of this
 * flow, wait for it in order without blocking the thread, and it can no longer cancel them.
 * An operator with a channel of its own (`buffer`, `flowOn`, `shareIn`) gives no such guarantee.
 *
 * @param ignoreCancelled skips events that are already cancelled, as `@EventHandler(ignoreCancelled = true)` does
 * @param includeSubclasses also emits subclasses of [T] that share its handler list, as `@EventHandler` does
 */
public inline fun <reified T : Event> flowEvent(
    plugin: Plugin,
    eventPriority: EventPriority = EventPriority.NORMAL,
    ignoreCancelled: Boolean = false,
    includeSubclasses: Boolean = false
): Flow<T> = flowEvent(
    plugin = plugin,
    clazz = T::class.java,
    eventPriority = eventPriority,
    ignoreCancelled = ignoreCancelled,
    includeSubclasses = includeSubclasses
)

/**
 * Returns a cold [Flow] that emits every Bukkit [Event] of the given [clazz], under the contract of the reified
 * overload; prefer that one when the type is known at compile time.
 *
 * @param ignoreCancelled skips events that are already cancelled, as `@EventHandler(ignoreCancelled = true)` does
 * @param includeSubclasses also emits subclasses of [clazz] that share its handler list, as `@EventHandler` does
 */
public fun <T : Event> flowEvent(
    plugin: Plugin,
    clazz: Class<T>,
    eventPriority: EventPriority = EventPriority.NORMAL,
    ignoreCancelled: Boolean = false,
    includeSubclasses: Boolean = false
): Flow<T> {
    return flow {
        val eventQueue = EventQueue(currentCoroutineContext())
        val eventListener = EventListener.Default()
        val eventExecutor = EventExecutor { _, event ->
            val isRequested = if (includeSubclasses) clazz.isInstance(event) else event.javaClass == clazz
            if (isRequested) eventQueue.send(event)
        }
        try {
            plugin.server.pluginManager.registerEvent(
                clazz,
                eventListener,
                eventPriority,
                eventExecutor,
                plugin,
                ignoreCancelled
            )
            while (true) emit(clazz.cast(eventQueue.receive()))
        } finally {
            eventListener.onDisable()
        }
    }
}

/** Keeps the signature that code compiled against 3.52 and older links to. */
@Deprecated("Kept for binary compatibility", level = DeprecationLevel.HIDDEN)
public fun <T : Event> flowEvent(
    plugin: Plugin,
    clazz: Class<T>,
    eventPriority: EventPriority = EventPriority.NORMAL
): Flow<Event> {
    return flowEvent(
        plugin = plugin,
        clazz = clazz,
        eventPriority = eventPriority,
        ignoreCancelled = false,
        includeSubclasses = false
    )
}
