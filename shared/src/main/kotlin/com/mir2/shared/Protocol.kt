package com.mir2.shared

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
        MOVE(9), CHAT(10), PING(11), ERROR(255);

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
}
