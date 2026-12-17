package com.mir2.core.protocol

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PacketFrameCodecTest {
    private val codec = PacketFrameCodec(maxPacketLength = 1024)

    @Test
    fun roundTripsLittleEndianHeaderAndPayload() {
        val encoded = codec.encode(
            PacketFrame(opcode = 0x1234, sequence = 0xABCD, checksum = 0x5A,
                body = byteArrayOf(0x10, 0x20, 0x30))
        )
        assertArrayEquals(
            byteArrayOf(10, 0, 0x34, 0x12, 0xCD.toByte(), 0xAB.toByte(), 0x5A, 0x10, 0x20, 0x30),
            encoded
        )
        val decoded = codec.decode(encoded)
        assertEquals(0x1234, decoded.opcode)
        assertEquals(0xABCD, decoded.sequence)
        assertEquals(0x5A, decoded.checksum)
        assertArrayEquals(byteArrayOf(0x10, 0x20, 0x30), decoded.payload())
    }

    @Test
    fun rejectsTruncatedHeader() {
        assertThrows(IllegalArgumentException::class.java) {
            codec.decode(byteArrayOf(7, 0, 1, 0, 0, 0))
        }
    }

    @Test
    fun rejectsDeclaredLengthMismatchAndTrailingBytes() {
        assertThrows(IllegalArgumentException::class.java) {
            codec.decode(byteArrayOf(8, 0, 1, 0, 0, 0, 0))
        }
        assertThrows(IllegalArgumentException::class.java) {
            codec.decode(byteArrayOf(7, 0, 1, 0, 0, 0, 0, 99))
        }
    }

    @Test
    fun rejectsLengthsOutsideConfiguredBounds() {
        val tinyCodec = PacketFrameCodec(maxPacketLength = PacketFrame.HEADER_SIZE)
        assertThrows(IllegalArgumentException::class.java) {
            tinyCodec.encode(PacketFrame(1, 1, 0, byteArrayOf(1)))
        }
        assertThrows(IllegalArgumentException::class.java) {
            codec.decode(byteArrayOf(5, 0, 1, 0, 0, 0, 0))
        }
        assertThrows(IllegalArgumentException::class.java) {
            codec.decode(byteArrayOf(0x01, 0x04, 1, 0, 0, 0, 0))
        }
    }

    @Test
    fun preservesChecksumWithoutClaimingToValidateIt() {
        val decoded = codec.decode(byteArrayOf(7, 0, 9, 0, 2, 0, 0xE7.toByte()))
        assertEquals(0xE7, decoded.checksum)
    }
}
