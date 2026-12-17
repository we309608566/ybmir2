package com.mir2.core.protocol.legacy

import com.mir2.core.config.LegacySessionConfig
import com.mir2.core.transport.ByteStreamConnection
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

class LegacyStreamSessionRegistryTest {
    @Test
    fun enforcesCapacityAndClosesRejectedConnection() {
        val registry = LegacyStreamSessionRegistry.configured(
            LegacySessionConfig(1, 4, 4.0, 4.0),
            clientToServer = true,
            onFrame = { _, _ -> }
        )
        val first = newConnection()
        val second = newConnection()
        try {
            assertNotNull(registry.register(first.first))
            assertNull(registry.register(second.first))
            assertFalse(second.first.isOpen)
            assertEquals(1, registry.activeSessionCount())
        } finally {
            registry.close()
            first.second.close()
            second.second.close()
        }
    }

    @Test
    fun dispatchesLegacyFrameAndRemovesSessionAfterPeerClose() {
        received.clear()
        val registry = LegacyStreamSessionRegistry.configured(
            LegacySessionConfig(2, 4, 4.0, 4.0),
            clientToServer = true,
            onFrame = { id, frame -> received += id to frame }
        )
        val (connection, peer) = newConnection()
        try {
            val id = registry.register(connection)!!
            val payload = LegacySixBitCodec.encode(
                "account/password".toByteArray(Charsets.US_ASCII)
            )
            val wire = LegacyFrameDecoder.encodeClientFrame(payload, 5)
            peer.write(wire, 0, 3)
            peer.flush()
            peer.write(wire, 3, wire.size - 3)
            peer.flush()

            await { received.size == 1 }
            assertEquals(id, received.single().first)
            assertEquals('5'.code.toByte(), received.single().second.clientSyncCode)
            peer.close()
            await { registry.activeSessionCount() == 0 }
        } finally {
            registry.close()
            peer.close()
        }
    }

    @Test
    fun explicitCloseRemovesSessionAndClosesPeerStream() {
        val registry = LegacyStreamSessionRegistry.configured(
            LegacySessionConfig(1, 2, 2.0, 2.0),
            clientToServer = true,
            onFrame = { _, _ -> }
        )
        val (connection, peer) = newConnection()
        val id = registry.register(connection)!!
        assertTrue(registry.closeSession(id))
        assertFalse(connection.isOpen)
        assertEquals(0, registry.activeSessionCount())
        registry.close()
        peer.close()
    }

    private fun newConnection(): Pair<TestConnection, PipedOutputStream> {
        val input = PipedInputStream()
        return TestConnection(input) to PipedOutputStream(input)
    }

    private fun await(condition: () -> Boolean) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2)
        while (!condition() && System.nanoTime() < deadline) Thread.sleep(5)
        assertTrue("condition timed out", condition())
    }

    companion object {
        private val received = CopyOnWriteArrayList<Pair<Long, LegacyFrame>>()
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
