package com.mir2.core.resource

import java.nio.ByteBuffer
import java.nio.ByteOrder

enum class WixError(val code: Int) {
    INVALID_INDEX_LENGTH(1101), OFFSET_OUT_OF_RANGE(1102),
    INVALID_HEADER(1103), INVALID_ENTRY_COUNT(1104), OFFSET_ORDER_INVALID(1105)
}

class WixIndexException(val error: WixError, message: String) : Exception(message)

/** WIX layout: 40-byte visible title, uint32 entry count, then uint32 LE offsets. */
class WixIndex private constructor(private val offsets: LongArray, private val nextOffsets: LongArray, private val wilLength: Long) {
    val imageCount: Int get() = offsets.size

    fun frameSlice(imageNumber: Int): FrameSlice? {
        if (imageNumber < 0 || imageNumber >= offsets.size) return null
        val start = offsets[imageNumber]
        if (start == 0L) return null
        val next = nextOffsets[imageNumber]
        if (start >= next || next > wilLength) return null
        return FrameSlice(start, next - start)
    }

    data class FrameSlice(val offset: Long, val length: Long)

    companion object {
        private const val HEADER_BYTES = 44
        private const val MAX_ENTRIES = 4_000_000

        fun parse(wixBytes: ByteArray, wilLength: Long): WixIndex {
            if (wilLength < 0 || wixBytes.size < HEADER_BYTES) {
                throw WixIndexException(WixError.INVALID_INDEX_LENGTH, "WIX header is truncated")
            }
            val title = wixBytes.copyOfRange(0, 40)
            if (title.none { (it.toInt() and 0xff) in 0x20..0x7e }) {
                throw WixIndexException(WixError.INVALID_HEADER, "WIX title is not a visible string")
            }
            val buffer = ByteBuffer.wrap(wixBytes).order(ByteOrder.LITTLE_ENDIAN)
            buffer.position(40)
            val count = buffer.int.toLong() and 0xffff_ffffL
            if (count > MAX_ENTRIES || count * 4L != wixBytes.size.toLong() - HEADER_BYTES) {
                throw WixIndexException(WixError.INVALID_ENTRY_COUNT, "invalid WIX entry count $count")
            }
            val entries = LongArray(count.toInt())
            var previousNonZero = 0L
            for (i in entries.indices) {
                val value = buffer.int.toLong() and 0xffff_ffffL
                if (value != 0L && value >= wilLength) {
                    throw WixIndexException(WixError.OFFSET_OUT_OF_RANGE, "WIX entry $i offset $value exceeds WIL length $wilLength")
                }
                if (value != 0L) {
                    if (previousNonZero != 0L && value <= previousNonZero) {
                        throw WixIndexException(WixError.OFFSET_ORDER_INVALID, "WIX entry $i offset $value is not after previous offset $previousNonZero")
                    }
                    previousNonZero = value
                }
                entries[i] = value
            }
            val nextOffsets = LongArray(entries.size)
            var next = wilLength
            for (i in entries.indices.reversed()) {
                nextOffsets[i] = next
                if (entries[i] != 0L) next = entries[i]
            }
            return WixIndex(entries, nextOffsets, wilLength)
        }
    }
}
