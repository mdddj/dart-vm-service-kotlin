package io.github.mdddj.dartvmservice

import io.github.mdddj.dartvmservice.types.StreamEvent
import io.github.mdddj.dartvmservice.types.StreamId
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.receiveAsFlow
import java.util.concurrent.CopyOnWriteArrayList

/**
 * A `Flow` of [StreamEvent]s. Ends when the connection closes.
 *
 * If the consumer falls more than the configured buffer behind, the oldest events
 * are dropped.
 */
class EventStream internal constructor(
    /** The stream this instance is restricted to, if any. */
    val streamId: StreamId?,
    private val flow: Flow<StreamEvent>,
) : Flow<StreamEvent> by flow

/**
 * Fans events out to the streams created while the socket is alive.
 *
 * Each subscriber owns a buffered channel that starts filling the moment it is
 * registered, so no event is lost between `streamListen` and the first `collect`
 * (the reference crate achieves this with a per-subscriber broadcast receiver).
 */
internal class EventHub(private val capacity: Int) {

    private class Subscriber(val filter: StreamId?, capacity: Int) {
        val channel: Channel<StreamEvent> =
            Channel(capacity.coerceAtLeast(1), BufferOverflow.DROP_OLDEST)
    }

    private val subscribers = CopyOnWriteArrayList<Subscriber>()

    @Volatile
    private var closed = false

    fun subscribe(filter: StreamId?): EventStream {
        if (closed) return EventStream(filter, emptyFlow())
        val subscriber = Subscriber(filter, capacity)
        subscribers.add(subscriber)
        val flow = subscriber.channel.receiveAsFlow()
            .onCompletion { subscribers.remove(subscriber) }
        return EventStream(filter, flow)
    }

    fun publish(event: StreamEvent) {
        for (subscriber in subscribers) {
            if (subscriber.filter == null || subscriber.filter == event.streamId) {
                subscriber.channel.trySend(event)
            }
        }
    }

    fun close() {
        closed = true
        subscribers.forEach { it.channel.close() }
        subscribers.clear()
    }
}
