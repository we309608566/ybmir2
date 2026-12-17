package com.mir2.core.protocol.legacy

/**
 * Delphi TDefaultMessage wire layout: 12 bytes, encoded to 16 6-bit characters.
 * Integer fields are little-endian. This is distinct from the internal
 * PacketFrame used by the Android local transport.
 */
data class LegacyDefaultMessage(
    val recog: Int,
    val ident: Int,
    val param: Int,
    val tag: Int,
    val series: Int
) {
    init {
        require(ident in 0..0xFFFF) { "ident must fit UInt16" }
        require(param in 0..0xFFFF) { "param must fit UInt16" }
        require(tag in 0..0xFFFF) { "tag must fit UInt16" }
        require(series in 0..0xFFFF) { "series must fit UInt16" }
    }

    fun encode(): ByteArray {
        val raw = ByteArray(RAW_SIZE)
        putIntLe(raw, 0, recog)
        putShortLe(raw, 4, ident)
        putShortLe(raw, 6, param)
        putShortLe(raw, 8, tag)
        putShortLe(raw, 10, series)
        return LegacySixBitCodec.encode(raw)
    }

    companion object {
        const val RAW_SIZE = 12
        const val ENCODED_SIZE = 16

        fun decode(encoded: ByteArray): LegacyDefaultMessage? {
            if (encoded.size < ENCODED_SIZE) return null
            val raw = LegacySixBitCodec.decode(encoded.copyOfRange(0, ENCODED_SIZE))
            if (raw.size < RAW_SIZE) return null
            return LegacyDefaultMessage(
                recog = readIntLe(raw, 0),
                ident = readUShortLe(raw, 4),
                param = readUShortLe(raw, 6),
                tag = readUShortLe(raw, 8),
                series = readUShortLe(raw, 10)
            )
        }

        private fun putIntLe(target: ByteArray, offset: Int, value: Int) {
            for (i in 0 until 4) target[offset + i] = (value ushr (i * 8)).toByte()
        }

        private fun putShortLe(target: ByteArray, offset: Int, value: Int) {
            target[offset] = value.toByte()
            target[offset + 1] = (value ushr 8).toByte()
        }

        private fun readIntLe(source: ByteArray, offset: Int): Int =
            (source[offset].toInt() and 0xFF) or
                ((source[offset + 1].toInt() and 0xFF) shl 8) or
                ((source[offset + 2].toInt() and 0xFF) shl 16) or
                ((source[offset + 3].toInt() and 0xFF) shl 24)

        private fun readUShortLe(source: ByteArray, offset: Int): Int =
            (source[offset].toInt() and 0xFF) or
                ((source[offset + 1].toInt() and 0xFF) shl 8)
    }
}
