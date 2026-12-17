package com.mir2.core.protocol

/**
 * Provisional internal packet envelope from docs/protocol.md.
 *
 * Wire layout (little-endian): totalLength:u16, opcode:u16, sequence:u16,
 * checksum:u8, payload:bytes. The checksum byte is preserved verbatim because
 * its algorithm has not been established; this codec MUST NOT claim to verify it.
 */
data class PacketFrame(
    val opcode: Int,
    val sequence: Int,
    val checksum: Int,
    private val body: ByteArray
) {
    init {
        require(opcode in 0..MAX_U16) { "opcode out of range" }
        require(sequence in 0..MAX_U16) { "sequence out of range" }
        require(checksum in 0..MAX_U8) { "checksum out of range" }
    }

    fun payload(): ByteArray = body.copyOf()

    companion object {
        const val HEADER_SIZE = 7
        const val MAX_U8 = 0xFF
        const val MAX_U16 = 0xFFFF
    }
}

/**
 * Encodes/decodes one complete packet. maxPacketLength is mandatory so the
 * caller must select the limit from the protocol configuration rather than
 * relying on an invented default.
 */
class PacketFrameCodec(private val maxPacketLength: Int) {
    init {
        require(maxPacketLength >= PacketFrame.HEADER_SIZE) {
            "maxPacketLength must fit the fixed packet header"
        }
        require(maxPacketLength <= PacketFrame.MAX_U16) {
            "maxPacketLength exceeds the u16 wire length"
        }
    }

    fun encode(frame: PacketFrame): ByteArray {
        val payload = frame.payload()
        val totalLength = PacketFrame.HEADER_SIZE + payload.size
        require(totalLength <= maxPacketLength) { "packet exceeds configured maximum" }
        require(totalLength <= PacketFrame.MAX_U16) { "packet length exceeds u16" }

        return ByteArray(totalLength).also { bytes ->
            putU16Le(bytes, 0, totalLength)
            putU16Le(bytes, 2, frame.opcode)
            putU16Le(bytes, 4, frame.sequence)
            bytes[6] = frame.checksum.toByte()
            payload.copyInto(bytes, PacketFrame.HEADER_SIZE)
        }
    }

    /** Decodes exactly one packet; trailing bytes and truncated frames are rejected. */
    fun decode(bytes: ByteArray): PacketFrame {
        require(bytes.size >= PacketFrame.HEADER_SIZE) { "truncated packet header" }
        val declaredLength = readU16Le(bytes, 0)
        require(declaredLength >= PacketFrame.HEADER_SIZE) { "invalid packet length" }
        require(declaredLength <= maxPacketLength) { "packet exceeds configured maximum" }
        require(bytes.size == declaredLength) { "packet size does not match declared length" }

        return PacketFrame(
            opcode = readU16Le(bytes, 2),
            sequence = readU16Le(bytes, 4),
            checksum = bytes[6].toInt() and PacketFrame.MAX_U8,
            body = bytes.copyOfRange(PacketFrame.HEADER_SIZE, declaredLength)
        )
    }

    private fun readU16Le(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8)

    private fun putU16Le(bytes: ByteArray, offset: Int, value: Int) {
        bytes[offset] = value.toByte()
        bytes[offset + 1] = (value ushr 8).toByte()
    }
}
