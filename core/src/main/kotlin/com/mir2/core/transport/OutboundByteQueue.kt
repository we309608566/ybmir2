package com.mir2.core.transport

import com.mir2.core.message.BoundedMessageQueue
import com.mir2.core.message.QueueOfferResult

/**
 * Bounded outbound handoff for a transport writer thread.
 * FULL is surfaced to the producer; reliable game commands must not be silently dropped.
 */
class OutboundByteQueue(capacity: Int) {
    private val queue = BoundedMessageQueue<OutboundBytes>(capacity)

    fun offer(bytes: ByteArray): OutboundOfferResult =
        when (queue.offer(OutboundBytes(bytes))) {
            QueueOfferResult.ACCEPTED -> OutboundOfferResult.ACCEPTED
            QueueOfferResult.FULL -> OutboundOfferResult.FULL
            QueueOfferResult.CLOSED -> OutboundOfferResult.CLOSED
        }

    fun poll(): OutboundBytes? = queue.poll()

    fun drain(maxItems: Int): List<OutboundBytes> = queue.drain(maxItems)

    fun close(discardPending: Boolean = false) = queue.close(discardPending)

    fun size(): Int = queue.size()
}
