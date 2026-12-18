package com.mir2.shared

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Shared wire contract. Length includes the six-byte header.
 * This is the v4 custom client/server protocol, not a claim of legacy wire compatibility.
 */
object Protocol {
    const val HEADER_SIZE = 6
    const val DEFAULT_PORT = 7100

    enum class Command(val id: Int) {
        LOGIN(1), SELECT_SERVER(2), SELECT_CHAR(3), ENTER_MAP(4),
        MAP_INFO(5), LOGIN_OK(6), PLAYER_LIST(7), MAGIC_LIST(8),
        MOVE(9), CHAT(10), PING(11),
        REGISTER(12), CHANGE_PASSWORD(13), REGISTER_OK(14), CHANGE_PASSWORD_OK(15),
        CREATE_CHAR(16), CHARACTER_LIST(17), DELETE_CHAR(18),
        ERROR(255);

        companion object {
            fun fromId(id: Int): Command? = entries.firstOrNull { it.id == id }
        }
    }

    data class Frame(val command: Command, val sequence: Int, val payload: ByteArray)

    fun encode(frame: Frame): ByteArray {
        val length = HEADER_SIZE + frame.payload.size
        require(length <= 0xFFFF) { "Frame too large: $length" }
        return ByteArray(length).also { out ->
            out[0] = (length ushr 8).toByte()
            out[1] = length.toByte()
            out[2] = (frame.command.id ushr 8).toByte()
            out[3] = frame.command.id.toByte()
            out[4] = (frame.sequence ushr 8).toByte()
            out[5] = frame.sequence.toByte()
            frame.payload.copyInto(out, HEADER_SIZE)
        }
    }

    fun decodeHeader(header: ByteArray): Triple<Int, Int, Int> {
        require(header.size == HEADER_SIZE)
        fun u16(i: Int) = ((header[i].toInt() and 0xff) shl 8) or (header[i + 1].toInt() and 0xff)
        val length = u16(0)
        require(length >= HEADER_SIZE) { "Invalid frame length: $length" }
        return Triple(length, u16(2), u16(4))
    }

    /** Decode an exact sequence of unsigned-16-bit-length-prefixed UTF-8 strings. */
    fun decodeStrings(payload: ByteArray, expectedCount: Int): List<String> {
        require(expectedCount >= 0) { "Expected string count must not be negative" }
        val input = ByteBuffer.wrap(payload).order(ByteOrder.BIG_ENDIAN)
        val values = ArrayList<String>(expectedCount)
        val decoder = Charsets.UTF_8.newDecoder()
            .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
            .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
        repeat(expectedCount) { index ->
            require(input.remaining() >= 2) { "Missing string length at index=" + index }
            val length = input.short.toInt() and 0xffff
            require(input.remaining() >= length) { "Truncated string at index=" + index + " length=" + length }
            val bytes = ByteArray(length)
            input.get(bytes)
            values += decoder.reset().decode(ByteBuffer.wrap(bytes)).toString()
        }
        require(!input.hasRemaining()) { "Unexpected trailing payload bytes=" + input.remaining() }
        return values
    }

    /**
     * Decode every complete frame from a write-mode receive buffer.
     * Incomplete headers/payloads remain compacted for the next socket read.
     */
    fun readAvailable(buffer: ByteBuffer): List<Frame> {
        val frames = ArrayList<Frame>()
        buffer.flip()
        try {
            while (buffer.remaining() >= HEADER_SIZE) {
                buffer.mark()
                val header = ByteArray(HEADER_SIZE)
                buffer.get(header)
                val (length, commandId, sequence) = decodeHeader(header)
                val payloadLength = length - HEADER_SIZE
                if (buffer.remaining() < payloadLength) {
                    buffer.reset()
                    break
                }
                val payload = ByteArray(payloadLength)
                buffer.get(payload)
                val command = Command.fromId(commandId)
                    ?: throw IllegalArgumentException("Unknown command id=$commandId")
                frames += Frame(command, sequence, payload)
            }
        } finally {
            buffer.compact()
        }
        require(buffer.hasRemaining()) { "Receive buffer exhausted by an incomplete frame" }
        return frames
    }
}

/** Strict decoder for the authoritative map-entry response. */
object MapInfoCodec {
    data class MapInfo(val mapId: Int, val x: Int, val y: Int)

    fun decode(payload: ByteArray): MapInfo {
        require(payload.size == 12) { "MAP_INFO must be exactly 12 bytes, got ${payload.size}" }
        val input = ByteBuffer.wrap(payload).order(ByteOrder.BIG_ENDIAN)
        val mapId = input.int
        val x = input.int
        val y = input.int
        require(mapId >= 0) { "Invalid MAP_INFO map id=$mapId" }
        require(x >= 0 && y >= 0) { "Invalid MAP_INFO position=($x,$y)" }
        return MapInfo(mapId, x, y)
    }
}

/** Shared movement payload layout used identically by Android client and JVM server. */
object MovementCodec {
    data class Request(val direction: Int, val x: Int, val y: Int, val running: Boolean)
    data class Position(val x: Int, val y: Int)

    /** Direction sectors: 0=N, then clockwise through NE/E/SE/S/SW/W/NW. */
    fun direction8(x: Float, y: Float): Int {
        if (!x.isFinite() || !y.isFinite()) return -1
        if (kotlin.math.hypot(x.toDouble(), y.toDouble()) <= 0.12) return -1
        val angle = Math.toDegrees(kotlin.math.atan2(y.toDouble(), x.toDouble()))
        return (((angle + 112.5 + 360.0) % 360.0) / 45.0).toInt() % 8
    }

    fun encodeRequest(value: Request): ByteArray {
        require(value.direction in 0..7)
        require(value.x in Short.MIN_VALUE..Short.MAX_VALUE && value.y in Short.MIN_VALUE..Short.MAX_VALUE)
        return ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN)
            .put(value.direction.toByte())
            .putShort(value.x.toShort())
            .putShort(value.y.toShort())
            .put(if (value.running) 1 else 0)
            .putShort(0)
            .array()
    }

    fun decodeRequest(payload: ByteArray): Request {
        require(payload.size == 8) { "MOVE request must be exactly 8 bytes, got ${payload.size}" }
        val buffer = ByteBuffer.wrap(payload).order(ByteOrder.BIG_ENDIAN)
        val direction = buffer.get().toInt() and 0xff
        val x = buffer.short.toInt()
        val y = buffer.short.toInt()
        val runningFlag = buffer.get().toInt() and 0xff
        val reserved = buffer.short.toInt() and 0xffff
        require(direction in 0..7) { "Invalid movement direction=$direction" }
        require(runningFlag in 0..1) { "Invalid movement running flag=$runningFlag" }
        require(reserved == 0) { "Invalid movement reserved field=$reserved" }
        return Request(direction, x, y, runningFlag == 1)
    }

    fun encodePosition(value: Position): ByteArray =
        ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putInt(value.x).putInt(value.y).array()

    fun decodePosition(payload: ByteArray): Position {
        require(payload.size == 8) { "MOVE position must be exactly 8 bytes, got ${payload.size}" }
        val buffer = ByteBuffer.wrap(payload).order(ByteOrder.BIG_ENDIAN)
        return Position(buffer.int, buffer.int)
    }
}
