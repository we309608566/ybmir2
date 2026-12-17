package com.mir2.core.message

/**
 * A bounded, non-blocking handoff queue for service-to-service commands.
 *
 * Producers never wait for the consumer. Callers must handle FULL explicitly:
 * reliable commands should be rejected/back-pressured, while only explicitly
 * lossy telemetry may be dropped by the caller.
 */
enum class QueueOfferResult {
    ACCEPTED,
    FULL,
    CLOSED
}

class BoundedMessageQueue<T>(val capacity: Int) {
    init {
        require(capacity > 0) { "capacity must be positive" }
    }

    private val items = ArrayDeque<T>()
    private var closed = false

    @Synchronized
    fun offer(item: T): QueueOfferResult {
        if (closed) return QueueOfferResult.CLOSED
        if (items.size >= capacity) return QueueOfferResult.FULL
        items.addLast(item)
        return QueueOfferResult.ACCEPTED
    }

    @Synchronized
    fun poll(): T? = if (items.isEmpty()) null else items.removeFirst()

    @Synchronized
    fun drain(maxItems: Int): List<T> {
        require(maxItems >= 0) { "maxItems must not be negative" }
        val count = minOf(maxItems, items.size)
        return List(count) { items.removeFirst() }
    }

    @Synchronized
    fun close(discardPending: Boolean = false) {
        closed = true
        if (discardPending) items.clear()
    }

    @Synchronized
    fun size(): Int = items.size

    @Synchronized
    fun isClosed(): Boolean = closed
}
