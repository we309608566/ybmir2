package com.mir2.core.transport

import java.io.ByteArrayOutputStream
import java.io.PipedInputStream
import java.io.PipedOutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ByteStreamSessionTest {
    @Test
    fun deliversInboundBytesAndWritesOutboundBytes() {
        val peerInput = PipedOutputStream()
        val inbound = PipedInputStream(peerInput)
        val outbound = ByteArrayOutputStream()
        val connection = FakeConnection(inbound, outbound)
        val received = CountDownLatch(1)
        val closed = CountDownLatch(1)
        var actual = ByteArray(0)
        val session = ByteStreamSession(
            connection = connection,
            outboundCapacity = 4,
            onBytesReceived = {
                actual = it
                received.countDown()
            },
            onClosed = { closed.countDown() }
        )

        session.start()
        peerInput.write(byteArrayOf(3, 4, 5))
        peerInput.flush()
        assertTrue("inbound callback timed out", received.await(2, TimeUnit.SECONDS))
        assertArrayEquals(byteArrayOf(3, 4, 5), actual)

        assertEquals(OutboundOfferResult.ACCEPTED, session.send(byteArrayOf(8, 9)))
        awaitCondition { outbound.toByteArray().contentEquals(byteArrayOf(8, 9)) }
        session.close()
        assertTrue("close callback timed out", closed.await(2, TimeUnit.SECONDS))
        assertFalse(session.isRunning)
    }

    @Test
    fun rejectsSendBeforeStartAndAfterClose() {
        val connection = FakeConnection(PipedInputStream(), ByteArrayOutputStream())
        val session = ByteStreamSession(connection, 1, {})
        assertEquals(OutboundOfferResult.CLOSED, session.send(byteArrayOf(1)))
        session.close()
        assertEquals(OutboundOfferResult.CLOSED, session.send(byteArrayOf(2)))
    }

    private fun awaitCondition(condition: () -> Boolean) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2)
        while (!condition() && System.nanoTime() < deadline) Thread.sleep(5)
        assertTrue("condition timed out", condition())
    }

    private class FakeConnection(
        override val input: PipedInputStream,
        override val output: ByteArrayOutputStream
    ) : ByteStreamConnection {
        private val open = AtomicBoolean(true)
        override val isOpen: Boolean
            get() = open.get()

        override fun close() {
            if (open.compareAndSet(true, false)) input.close()
        }
    }
}
