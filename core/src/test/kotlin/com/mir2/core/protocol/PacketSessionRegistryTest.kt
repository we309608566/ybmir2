package com.mir2.core.protocol

import com.mir2.core.security.TokenBucketRateLimiter
import com.mir2.core.transport.ByteStreamConnection
import com.mir2.core.transport.OutboundOfferResult
import java.io.ByteArrayOutputStream
import java.io.PipedInputStream
import java.io.PipedOutputStream
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PacketSessionRegistryTest {
    @Test
    fun enforcesCapacityAndClosesRejectedConnection() {
        val registry = registry(maxSessions = 1)
        val firstPeer = PipedOutputStream()
        val first = TestConnection(PipedInputStream(firstPeer))
        val firstId = registry.register(first)
        assertNotNull(firstId)
        assertEquals(1, registry.activeSessionCount())

        val rejected = TestConnection(PipedInputStream())
        assertNull(registry.register(rejected))
        assertTrue(rejected.closed.get())
        assertEquals(1, registry.activeSessionCount())

        registry.close()
        assertTrue(first.closed.get())
        assertEquals(0, registry.activeSessionCount())
        firstPeer.close()
    }

    @Test
    fun dispatchesPacketsAndRemovesSessionAfterPeerCloses() {
        val received = CopyOnWriteArrayList<Pair<Long, Int>>()
        val registry = registry(maxSessions = 2) { id, packet ->
            received += id to packet.opcode
        }
        val peer = PipedOutputStream()
        val connection = TestConnection(PipedInputStream(peer))
        val id = registry.register(connection)
        assertNotNull(id)

        val codec = PacketFrameCodec(128)
        peer.write(codec.encode(PacketFrame(0x21, 1, 0, byteArrayOf(7))))
        peer.flush()
        await { received.size == 1 }
        assertEquals(id to 0x21, received.single())

        peer.close()
        await { registry.activeSessionCount() == 0 }
        assertEquals(OutboundOfferResult.CLOSED, registry.send(checkNotNull(id), PacketFrame(1, 1, 0, byteArrayOf())))
    }

    @Test
    fun explicitSessionCloseIsIdempotentlyTracked() {
        val registry = registry(maxSessions = 1)
        val peer = PipedOutputStream()
        val connection = TestConnection(PipedInputStream(peer))
        val id = checkNotNull(registry.register(connection))

        assertTrue(registry.closeSession(id))
        assertFalse(registry.closeSession(id))
        assertTrue(connection.closed.get())
        assertEquals(0, registry.activeSessionCount())
        registry.close()
        peer.close()
    }

    private fun registry(
        maxSessions: Int,
        packetHandler: (Long, PacketFrame) -> Unit = { _, _ -> }
    ) = PacketSessionRegistry(
        maxSessions = maxSessions,
        sessionFactory = { connection, onPacket, onClosed ->
            PacketStreamSession(
                connection = connection,
                codec = PacketFrameCodec(128),
                maxPacketLength = 128,
                outboundCapacity = 4,
                inboundRateLimiter = TokenBucketRateLimiter(8.0, 8.0),
                onPacket = onPacket,
                onClosed = onClosed
            )
        },
        onPacket = packetHandler
    )

    private fun await(condition: () -> Boolean) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2)
        while (!condition() && System.nanoTime() < deadline) Thread.sleep(5)
        assertTrue("condition timed out", condition())
    }

    private class TestConnection(
        override val input: PipedInputStream
    ) : ByteStreamConnection {
        override val output = ByteArrayOutputStream()
        val closed = AtomicBoolean(false)
        override val isOpen: Boolean get() = !closed.get()

        override fun close() {
            if (closed.compareAndSet(false, true)) input.close()
        }
    }
}
