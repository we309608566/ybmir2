package com.mir2.core.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PacketStreamDecoderTest {
    private val codec = PacketFrameCodec(128)

    @Test
    fun reconstructsPacketSplitAcrossTransportReads() {
        val decoder = PacketStreamDecoder(codec, 128)
        val packet = codec.encode(PacketFrame(7, 8, 9, byteArrayOf(1, 2, 3)))
        assertTrue(decoder.append(packet.copyOfRange(0, 3)).isEmpty())
        assertEquals(3, decoder.pendingByteCount())
        val decoded = decoder.append(packet.copyOfRange(3, packet.size))
        assertEquals(1, decoded.size)
        assertEquals(7, decoded.single().opcode)
        assertEquals(0, decoder.pendingByteCount())
    }

    @Test
    fun emitsMultiplePacketsFromOneRead() {
        val decoder = PacketStreamDecoder(codec, 128)
        val first = codec.encode(PacketFrame(1, 1, 0, byteArrayOf(10)))
        val second = codec.encode(PacketFrame(2, 2, 0, byteArrayOf(20, 21)))
        val combined = first + second
        val decoded = decoder.append(combined)
        assertEquals(listOf(1, 2), decoded.map { it.opcode })
        assertEquals(0, decoder.pendingByteCount())
    }

    @Test
    fun rejectsInvalidLengthAsSoonAsHeaderIsAvailable() {
        val decoder = PacketStreamDecoder(codec, 128)
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            decoder.append(byteArrayOf(1, 0))
        }
    }

    @Test
    fun resetDiscardsIncompletePacket() {
        val decoder = PacketStreamDecoder(codec, 128)
        val packet = codec.encode(PacketFrame(3, 4, 0, byteArrayOf(5)))
        decoder.append(packet.copyOfRange(0, 4))
        decoder.reset()
        assertEquals(0, decoder.pendingByteCount())
    }
}
