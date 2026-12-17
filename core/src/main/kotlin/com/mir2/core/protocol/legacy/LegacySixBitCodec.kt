package com.mir2.core.protocol.legacy

/**
 * Legacy Mir2 6-bit byte codec, matching the OLDMODE path in Delphi EDcode.pas.
 * Each encoded character is in the range 0x3C..0x7B. The newer mask transform
 * is intentionally not applied: the referenced Delphi client selects OLDMODE.
 */
object LegacySixBitCodec {
    private const val OFFSET = 0x3C

    fun encode(source: ByteArray): ByteArray {
        if (source.isEmpty()) return ByteArray(0)
        val outputSize = (source.size.toLong() * 4L + 2L) / 3L
        require(outputSize <= Int.MAX_VALUE) { "encoded data is too large" }
        val destination = ByteArray(outputSize.toInt())
        var restCount = 0
        var rest = 0
        var position = 0

        for (value in source) {
            if (position >= destination.size) break
            val current = value.toInt() and 0xFF
            val made = (rest or (current ushr (2 + restCount))) and 0x3F
            rest = ((current shl (8 - (2 + restCount))) ushr 2) and 0x3F
            restCount += 2

            if (restCount < 6) {
                destination[position++] = (made + OFFSET).toByte()
            } else {
                if (position < destination.size - 1) {
                    destination[position++] = (made + OFFSET).toByte()
                    destination[position++] = (rest + OFFSET).toByte()
                } else {
                    destination[position++] = (made + OFFSET).toByte()
                }
                restCount = 0
                rest = 0
            }
        }

        if (restCount > 0 && position < destination.size) {
            destination[position++] = (rest + OFFSET).toByte()
        }
        return destination.copyOf(position)
    }

    /**
     * Decodes the original byte range rule: characters below 0x3C invalidate
     * the entire input. The Delphi implementation does not impose an upper
     * bound check, so this method preserves its low-six-bit behavior.
     */
    fun decode(source: ByteArray): ByteArray {
        if (source.isEmpty()) return ByteArray(0)
        val destination = ByteArray(source.size)
        val masks = intArrayOf(0, 0, 0, 0xFC, 0xF8, 0xF0, 0xE0, 0xC0)
        var bitPosition = 2
        var madeBits = 0
        var outputPosition = 0
        var temporary = 0

        for (value in source) {
            val current = value.toInt() and 0xFF
            if (current < OFFSET) return ByteArray(0)
            val sixBits = current - OFFSET
            if (outputPosition >= destination.size) break

            if (madeBits + 6 >= 8) {
                val decoded = temporary or ((sixBits and 0x3F) ushr (6 - bitPosition))
                destination[outputPosition++] = decoded.toByte()
                madeBits = 0
                if (bitPosition < 6) {
                    bitPosition += 2
                } else {
                    bitPosition = 2
                    continue
                }
            }

            temporary = (sixBits shl bitPosition) and masks[bitPosition]
            madeBits += 8 - bitPosition
        }
        return destination.copyOf(outputPosition)
    }
}
