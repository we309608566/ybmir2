package com.mir2.core.message

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BoundedMessageQueueTest {
    @Test
    fun enforcesCapacityAndFifoOrder() {
        val queue = BoundedMessageQueue<Int>(2)

        assertEquals(QueueOfferResult.ACCEPTED, queue.offer(10))
        assertEquals(QueueOfferResult.ACCEPTED, queue.offer(20))
        assertEquals(QueueOfferResult.FULL, queue.offer(30))
        assertEquals(2, queue.size())
        assertEquals(10, queue.poll())
        assertEquals(QueueOfferResult.ACCEPTED, queue.offer(30))
        assertEquals(listOf(20, 30), queue.drain(8))
        assertNull(queue.poll())
    }

    @Test
    fun closeRejectsNewItemsAndCanPreservePendingItems() {
        val queue = BoundedMessageQueue<String>(2)
        queue.offer("pending")

        queue.close()

        assertTrue(queue.isClosed())
        assertEquals(QueueOfferResult.CLOSED, queue.offer("late"))
        assertEquals("pending", queue.poll())
        assertNull(queue.poll())
    }

    @Test
    fun closeCanDiscardPendingItems() {
        val queue = BoundedMessageQueue<Int>(3)
        queue.offer(1)
        queue.offer(2)

        queue.close(discardPending = true)

        assertEquals(0, queue.size())
        assertNull(queue.poll())
        assertFalse(queue.offer(3) == QueueOfferResult.ACCEPTED)
    }

    @Test
    fun drainHonorsRequestedMaximum() {
        val queue = BoundedMessageQueue<Int>(5)
        (1..4).forEach { queue.offer(it) }

        assertEquals(listOf(1, 2), queue.drain(2))
        assertEquals(listOf(3, 4), queue.drain(5))
    }
}
