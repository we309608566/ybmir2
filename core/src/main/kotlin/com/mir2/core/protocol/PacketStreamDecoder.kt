package com.mir2.core.protocol

/**
 * Converts arbitrary transport read chunks into complete packet frames.
 * A stream read may contain a partial header, a partial packet, or many packets.
 */
class PacketStreamDecoder(
    private val codec: PacketFrameCodec,
    private val maxPacketLength: Int
) {
    private var pending = ByteArray(0)

    init {
        require(maxPacketLength >= PacketFrame.HEADER_SIZE)
        require(maxPacketLength <= PacketFrame.MAX_U16)
    }

    @Synchronized
    fun append(chunk: ByteArray): List<PacketFrame> {
        if (chunk.isEmpty()) return emptyList()
        require(pending.size.toLong() + chunk.size.toLong() <=
            maxPacketLength.toLong() + chunk.size.toLong()) {
            "buffer size overflow"
        }

        val combined = ByteArray(pending.size + chunk.size)
        pending.copyInto(combined)
        chunk.copyInto(combined, pending.size)
        var offset = 0
        val frames = ArrayList<PacketFrame>()

        while (combined.size - offset >= 2) {
            val declaredLength = (combined[offset].toInt() and 0xFF) or
                ((combined[offset + 1].toInt() and 0xFF) shl 8)
            require(declaredLength >= PacketFrame.HEADER_SIZE) { "invalid packet length" }
            require(declaredLength <= maxPacketLength) { "packet exceeds configured maximum" }
            if (combined.size - offset < declaredLength) break

            frames += codec.decode(combined.copyOfRange(offset, offset + declaredLength))
            offset += declaredLength
        }

        pending = combined.copyOfRange(offset, combined.size)
        require(pending.size < maxPacketLength) { "incomplete packet exceeds configured maximum" }
        return frames
    }

    @Synchronized
    fun pendingByteCount(): Int = pending.size

    @Synchronized
    fun reset() {
        pending.fill(0)
        pending = ByteArray(0)
    }
}
