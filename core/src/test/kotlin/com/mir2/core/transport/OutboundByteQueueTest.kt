package com.mir2.core.transport

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OutboundByteQueueTest {
    @Test
    fun preservesFifoAndReportsCapacityPressure() {
        val queue = OutboundByteQueue(2)
        assertEquals(OutboundOfferResult.ACCEPTED, queue.offer(byteArrayOf(1)))
        assertEquals(OutboundOfferResult.ACCEPTED, queue.offer(byteArrayOf(2)))
        assertEquals(OutboundOfferResult.FULL, queue.offer(byteArrayOf(3)))
        assertArrayEquals(byteArrayOf(1), queue.poll()!!.copyToByteArray())
        assertArrayEquals(byteArrayOf(2), queue.poll()!!.copyToByteArray())
        assertNull(queue.poll())
    }

    @Test
    fun closeRejectsNewDataAndCanDiscardPendingData() {
        val queue = OutboundByteQueue(2)
        queue.offer(byteArrayOf(7))
        queue.close(discardPending = true)
        assertEquals(OutboundOfferResult.CLOSED, queue.offer(byteArrayOf(8)))
        assertEquals(0, queue.size())
    }

    @Test
    fun closeCanPreservePendingDataForGracefulDrain() {
        val queue = OutboundByteQueue(2)
        queue.offer(byteArrayOf(9))
        queue.close()
        assertEquals(OutboundOfferResult.CLOSED, queue.offer(byteArrayOf(10)))
        assertArrayEquals(byteArrayOf(9), queue.drain(1).single().copyToByteArray())
    }
}
