package com.mir2.core.protocol.legacy

import com.mir2.core.security.TokenBucketRateLimiter
import com.mir2.core.transport.ByteStreamConnection
import java.io.ByteArrayOutputStream
import java.io.PipedInputStream
import java.io.PipedOutputStream
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LegacyStreamSessionTest {
    @Test
    fun decodesFramesAcrossTransportReadBoundaries() {
        val inbound = PipedInputStream()
        val peer = PipedOutputStream(inbound)
        val received = CopyOnWriteArrayList<LegacyFrame>()
        val connection = TestConnection(inbound)
        val session = LegacyStreamSession(
            connection = connection,
            outboundQueueCapacity = 4,
            clientToServer = true,
            inboundRateLimiter = TokenBucketRateLimiter(4.0, 4.0),
            onFrame = { received += it }
        )

        try {
            session.start()
            val message = LegacyDefaultMessage(7, 2001, 0, 0, 0)
            val wire = LegacyPacketCodec.encodeClient(
                message,
                "name/pass".toByteArray(Charsets.US_ASCII),
                syncCode = 3
            )
            peer.write(wire, 0, 5)
            peer.flush()
            peer.write(wire, 5, wire.size - 5)
            peer.flush()

            await { received.size == 1 }
            val packet = LegacyPacketCodec.decodeStandard(received.single())
            assertEquals(message, packet?.message)
            assertEquals("name/pass", String(packet!!.body, Charsets.US_ASCII))
            assertEquals('3'.code.toByte(), received.single().clientSyncCode)
        } finally {
            session.close()
            peer.close()
        }
    }

    private fun await(condition: () -> Boolean) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2)
        while (!condition() && System.nanoTime() < deadline) Thread.sleep(5)
        assertTrue("condition timed out", condition())
    }

    private class TestConnection(
        override val input: PipedInputStream
    ) : ByteStreamConnection {
        override val output = ByteArrayOutputStream()
        private val closed = AtomicBoolean(false)
        override val isOpen: Boolean get() = !closed.get()

        override fun close() {
            if (closed.compareAndSet(false, true)) input.close()
        }
    }
}
