package com.mir2.core.protocol.legacy

/**
 * A legacy TCP stream scanner for #payload! frames and '*' keepalives.
 * Client-to-server frames may carry a leading ASCII sync digit (1..9);
 * server-to-client frames do not. TCP read boundaries are never frame boundaries.
 */
class LegacyFrameDecoder(
    private val clientToServer: Boolean,
    private val onKeepAlive: () -> Unit = {},
    private val onClientCode: (Byte) -> Unit = {}
) {
    private var pending = ByteArray(0)

    @Synchronized
    fun feed(bytes: ByteArray): List<LegacyFrame> {
        if (bytes.isEmpty()) return emptyList()
        if (pending.size.toLong() + bytes.size.toLong() > MAX_RECV_BUFFER.toLong()) {
            reset()
            throw LegacyFrameOverflowException(
                "legacy receive buffer exceeded $MAX_RECV_BUFFER bytes"
            )
        }

        val combined = ByteArray(pending.size + bytes.size)
        pending.copyInto(combined)
        bytes.copyInto(combined, pending.size)

        val filtered = ByteArray(combined.size)
        var filteredSize = 0
        for (value in combined) {
            if (value == KEEPALIVE) onKeepAlive()
            else filtered[filteredSize++] = value
        }

        val frames = ArrayList<LegacyFrame>()
        var cursor = 0
        while (cursor < filteredSize) {
            if (filtered[cursor] != FRAME_START) {
                cursor++
                continue
            }

            var end = cursor + 1
            while (end < filteredSize && filtered[end] != FRAME_END) end++
            if (end >= filteredSize) break

            var payloadStart = cursor + 1
            var code: Byte? = null
            if (clientToServer && payloadStart < end) {
                val first = filtered[payloadStart]
                if (first in '0'.code.toByte()..'9'.code.toByte()) {
                    code = first
                    onClientCode(first)
                    payloadStart++
                }
            }

            if (payloadStart < end) {
                frames += LegacyFrame(filtered.copyOfRange(payloadStart, end), code)
            }
            cursor = end + 1
        }

        pending = filtered.copyOfRange(cursor, filteredSize)
        return frames
    }

    @Synchronized
    fun pendingBytes(): Int = pending.size

    @Synchronized
    fun reset() {
        pending = ByteArray(0)
    }

    companion object {
        const val MAX_RECV_BUFFER = 64 * 1024
        private const val FRAME_START: Byte = 0x23 // '#'
        private const val FRAME_END: Byte = 0x21 // '!'
        private const val KEEPALIVE: Byte = 0x2A // '*'

        fun encodeClientFrame(payload: ByteArray, syncCode: Int): ByteArray {
            require(syncCode in 1..9) { "client sync code must be 1..9" }
            return byteArrayOf(FRAME_START, ('0'.code + syncCode).toByte()) +
                payload + byteArrayOf(FRAME_END)
        }

        fun encodeServerFrame(payload: ByteArray): ByteArray =
            byteArrayOf(FRAME_START) + payload + byteArrayOf(FRAME_END)

        fun encodeKeepAlive(): ByteArray = byteArrayOf(KEEPALIVE)
    }
}

data class LegacyFrame(
    val payload: ByteArray,
    val clientSyncCode: Byte?
)

class LegacyFrameOverflowException(message: String) : IllegalStateException(message)
