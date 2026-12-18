package com.mir2.shared

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.ByteBuffer


class ProtocolIncrementalDecoderTest {
    @Test
    fun preservesPartialHeaderUntilNextRead() {
        val bytes = Protocol.encode(Protocol.Frame(Protocol.Command.PING, 9, byteArrayOf()))
        val buffer = ByteBuffer.allocate(64)
        buffer.put(bytes, 0, 3)
        assertEquals(emptyList<Protocol.Frame>(), Protocol.readAvailable(buffer))
        buffer.put(bytes, 3, bytes.size - 3)
        val decoded = Protocol.readAvailable(buffer)
        assertEquals(1, decoded.size)
        assertEquals(Protocol.Command.PING, decoded[0].command)
        assertEquals(9, decoded[0].sequence)
        assertArrayEquals(byteArrayOf(), decoded[0].payload)
    }

    @Test
    fun preservesPartialPayloadUntilNextRead() {
        val bytes = Protocol.encode(Protocol.Frame(Protocol.Command.CHAT, 12, byteArrayOf(1, 2, 3, 4)))
        val buffer = ByteBuffer.allocate(64)
        buffer.put(bytes, 0, bytes.size - 2)
        assertEquals(emptyList<Protocol.Frame>(), Protocol.readAvailable(buffer))
        buffer.put(bytes, bytes.size - 2, 2)
        val decoded = Protocol.readAvailable(buffer)
        assertEquals(1, decoded.size)
        assertEquals(Protocol.Command.CHAT, decoded[0].command)
        assertEquals(12, decoded[0].sequence)
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), decoded[0].payload)
    }

    @Test
    fun decodesMultipleCoalescedFramesInOrder() {
        val first = Protocol.encode(Protocol.Frame(Protocol.Command.PING, 1, byteArrayOf()))
        val second = Protocol.encode(Protocol.Frame(Protocol.Command.CHAT, 2, byteArrayOf(7)))
        val buffer = ByteBuffer.allocate(64)
        buffer.put(first)
        buffer.put(second)
        val decoded = Protocol.readAvailable(buffer)
        assertEquals(2, decoded.size)
        assertEquals(Protocol.Command.PING, decoded[0].command)
        assertEquals(1, decoded[0].sequence)
        assertArrayEquals(byteArrayOf(), decoded[0].payload)
        assertEquals(Protocol.Command.CHAT, decoded[1].command)
        assertEquals(2, decoded[1].sequence)
        assertArrayEquals(byteArrayOf(7), decoded[1].payload)
    }

    @Test
    fun rejectsUnknownCommandIds() {
        val buffer = ByteBuffer.allocate(16)
        buffer.put(byteArrayOf(0, 6, 0, 99, 0, 1))
        var rejected = false
        try {
            Protocol.readAvailable(buffer)
        } catch (_: IllegalArgumentException) {
            rejected = true
        }
        assertEquals(true, rejected)
    }
}


class ProtocolStringPayloadTest {
    private fun payload(vararg values: String): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        values.forEach { value ->
            val bytes = value.toByteArray(Charsets.UTF_8)
            out.write((bytes.size ushr 8) and 0xff)
            out.write(bytes.size and 0xff)
            out.write(bytes)
        }
        return out.toByteArray()
    }

    @Test
    fun decodesExactUtf8StringSequence() {
        assertEquals(listOf("account", "密码", ""), Protocol.decodeStrings(payload("account", "密码", ""), 3))
    }

    @Test
    fun rejectsMissingLengthAndTruncatedString() {
        for (bytes in listOf(byteArrayOf(1), byteArrayOf(0, 3, 65))) {
            var rejected = false
            try {
                Protocol.decodeStrings(bytes, 1)
            } catch (_: IllegalArgumentException) {
                rejected = true
            }
            assertEquals(true, rejected)
        }
    }

    @Test
    fun rejectsUnexpectedTrailingBytesAndWrongStringCount() {
        for ((bytes, count) in listOf(payload("one", "two") to 1, payload("one") to 2)) {
            var rejected = false
            try {
                Protocol.decodeStrings(bytes, count)
            } catch (_: IllegalArgumentException) {
                rejected = true
            }
            assertEquals(true, rejected)
        }
    }

    @Test
    fun rejectsMalformedUtf8() {
        var rejected = false
        try {
            Protocol.decodeStrings(byteArrayOf(0, 1, 0xC3.toByte()), 1)
        } catch (_: java.nio.charset.CharacterCodingException) {
            rejected = true
        }
        assertEquals(true, rejected)
    }
}

class ProtocolTest {
    @Test
    fun encodesSixByteBigEndianHeader() {
        val frame = Protocol.Frame(Protocol.Command.LOGIN, 0x1234, byteArrayOf(1, 2, 3))
        val bytes = Protocol.encode(frame)
        assertArrayEquals(byteArrayOf(0, 9, 0, 1, 0x12, 0x34, 1, 2, 3), bytes)
        val (length, command, sequence) = Protocol.decodeHeader(bytes.copyOfRange(0, Protocol.HEADER_SIZE))
        assertEquals(9, length)
        assertEquals(Protocol.Command.LOGIN.id, command)
        assertEquals(0x1234, sequence)
    }

    @Test
    fun decodesEmptyPayloadFrame() {
        val bytes = Protocol.encode(Protocol.Frame(Protocol.Command.PING, 7, byteArrayOf()))
        val decoded = Protocol.decodeHeader(bytes.copyOfRange(0, Protocol.HEADER_SIZE))
        assertEquals(Protocol.HEADER_SIZE, decoded.first)
        assertEquals(Protocol.Command.PING.id, decoded.second)
        assertEquals(7, decoded.third)
    }
}

class MovementCodecTest {
    @Test
    fun movementRequestRoundTripsDirectionCoordinatesAndMode() {
        val request = MovementCodec.Request(7, 123, 45, true)
        assertEquals(request, MovementCodec.decodeRequest(MovementCodec.encodeRequest(request)))
    }

    @Test
    fun authoritativePositionRoundTrips() {
        val position = MovementCodec.Position(100, 101)
        assertEquals(position, MovementCodec.decodePosition(MovementCodec.encodePosition(position)))
    }

    @Test
    fun movementPositionDecoderRejectsTruncatedAndExtendedPackets() {
        for (payload in listOf(ByteArray(7), ByteArray(9))) {
            var rejected = false
            try {
                MovementCodec.decodePosition(payload)
            } catch (_: IllegalArgumentException) {
                rejected = true
            }
            assertEquals(true, rejected)
        }
    }

    @Test
    fun movementRequestDecoderRejectsInvalidDirectionAndLength() {
        val invalidDirection = byteArrayOf(8, 0, 1, 0, 2, 0, 0, 0)
        var directionRejected = false
        try {
            MovementCodec.decodeRequest(invalidDirection)
        } catch (_: IllegalArgumentException) {
            directionRejected = true
        }
        assertEquals(true, directionRejected)

        var lengthRejected = false
        try {
            MovementCodec.decodeRequest(ByteArray(7))
        } catch (_: IllegalArgumentException) {
            lengthRejected = true
        }
        assertEquals(true, lengthRejected)
    }

    @Test
    fun movementRequestRejectsInvalidRunningFlagAndReservedBits() {
        val invalidRunning = byteArrayOf(2, 0, 1, 0, 2, 2, 0, 0)
        val invalidReserved = byteArrayOf(2, 0, 1, 0, 2, 1, 0, 1)
        for (payload in listOf(invalidRunning, invalidReserved)) {
            var rejected = false
            try {
                MovementCodec.decodeRequest(payload)
            } catch (_: IllegalArgumentException) {
                rejected = true
            }
            assertEquals(true, rejected)
        }
    }

    @Test
    fun joystickRejectsNonFiniteDirectionVectors() {
        assertEquals(-1, MovementCodec.direction8(Float.NaN, 1f))
        assertEquals(-1, MovementCodec.direction8(1f, Float.NaN))
        assertEquals(-1, MovementCodec.direction8(Float.POSITIVE_INFINITY, 0f))
        assertEquals(-1, MovementCodec.direction8(0f, Float.NEGATIVE_INFINITY))
    }

    @Test
    fun joystickMapsAllEightDirectionsClockwiseFromNorth() {
        assertEquals(0, MovementCodec.direction8(0f, -1f))
        assertEquals(1, MovementCodec.direction8(1f, -1f))
        assertEquals(2, MovementCodec.direction8(1f, 0f))
        assertEquals(3, MovementCodec.direction8(1f, 1f))
        assertEquals(4, MovementCodec.direction8(0f, 1f))
        assertEquals(5, MovementCodec.direction8(-1f, 1f))
        assertEquals(6, MovementCodec.direction8(-1f, 0f))
        assertEquals(7, MovementCodec.direction8(-1f, -1f))
        assertEquals(-1, MovementCodec.direction8(0f, 0f))
        assertEquals(-1, MovementCodec.direction8(0.1f, 0f))
    }
}


class MapInfoCodecTest {
    @Test
    fun decodesExactMapAndSpawnCoordinates() {
        val payload = ByteBuffer.allocate(12).putInt(7).putInt(120).putInt(88).array()
        assertEquals(MapInfoCodec.MapInfo(7, 120, 88), MapInfoCodec.decode(payload))
    }

    @Test
    fun rejectsInvalidLengthAndNegativeMapIdOrCoordinates() {
        val invalid = listOf(
            ByteArray(11),
            ByteBuffer.allocate(12).putInt(-1).putInt(0).putInt(0).array(),
            ByteBuffer.allocate(12).putInt(1).putInt(-1).putInt(0).array(),
            ByteBuffer.allocate(12).putInt(1).putInt(0).putInt(-1).array()
        )
        for (payload in invalid) {
            var rejected = false
            try {
                MapInfoCodec.decode(payload)
            } catch (_: IllegalArgumentException) {
                rejected = true
            }
            assertEquals(true, rejected)
        }
    }
}
