package com.mir2.core.protocol

import com.mir2.core.security.TokenBucketRateLimiter
import com.mir2.core.transport.ByteStreamConnection
import com.mir2.core.transport.OutboundOfferResult
import java.io.ByteArrayOutputStream
import java.io.PipedInputStream
import java.io.PipedOutputStream
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PacketStreamSessionTest {
    @Test
    fun decodesPacketsAndAppliesLimiterPerPacket() {
        val peer = PipedOutputStream()
        val input = PipedInputStream(peer)
        val output = ByteArrayOutputStream()
        val received = CopyOnWriteArrayList<Int>()
        val closed = CountDownLatch(1)
        val cause = AtomicReference<Throwable?>()
        val codec = PacketFrameCodec(128)
        val session = PacketStreamSession(
            connection = TestConnection(input, output),
            codec = codec,
            maxPacketLength = 128,
            outboundCapacity = 4,
            inboundRateLimiter = TokenBucketRateLimiter(2.0, 1.0) { 0L },
            onPacket = { received += it.opcode },
            onClosed = {
                cause.set(it)
                closed.countDown()
            }
        )

        session.start()
        val first = codec.encode(PacketFrame(1, 1, 0, byteArrayOf()))
        val second = codec.encode(PacketFrame(2, 2, 0, byteArrayOf()))
        peer.write(first + second)
        peer.flush()
        await { received.size == 2 }
        assertEquals(listOf(1, 2), received.toList())

        assertEquals(OutboundOfferResult.ACCEPTED, session.send(PacketFrame(3, 3, 0, byteArrayOf(9))))
        await { output.toByteArray().isNotEmpty() }
        session.close()
        assertTrue(closed.await(2, TimeUnit.SECONDS))
    }

    @Test
    fun closesSessionWhenPacketRateLimitIsExceeded() {
        val peer = PipedOutputStream()
        val input = PipedInputStream(peer)
        val closed = CountDownLatch(1)
        val cause = AtomicReference<Throwable?>()
        val codec = PacketFrameCodec(128)
        val session = PacketStreamSession(
            connection = TestConnection(input, ByteArrayOutputStream()),
            codec = codec,
            maxPacketLength = 128,
            outboundCapacity = 2,
            inboundRateLimiter = TokenBucketRateLimiter(1.0, 1.0) { 0L },
            onPacket = {},
            onClosed = {
                cause.set(it)
                closed.countDown()
            }
        )

        session.start()
        val one = codec.encode(PacketFrame(1, 1, 0, byteArrayOf()))
        val two = codec.encode(PacketFrame(2, 2, 0, byteArrayOf()))
        peer.write(one + two)
        peer.flush()
        assertTrue(closed.await(2, TimeUnit.SECONDS))
        assertTrue(cause.get() is InboundRateLimitExceededException)
    }

    private fun await(condition: () -> Boolean) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2)
        while (!condition() && System.nanoTime() < deadline) Thread.sleep(5)
        assertTrue("condition timed out", condition())
    }

    private class TestConnection(
        override val input: PipedInputStream,
        override val output: ByteArrayOutputStream
    ) : ByteStreamConnection {
        @Volatile private var open = true
        override val isOpen: Boolean get() = open
        override fun close() {
            open = false
            input.close()
        }
    }
}
