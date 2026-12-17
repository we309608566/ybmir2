package com.mir2.core.resource

import java.nio.ByteBuffer
import java.nio.ByteOrder

enum class WixError(val code: Int) { INVALID_INDEX_LENGTH(1101), OFFSET_OUT_OF_RANGE(1102) }

class WixIndexException(val error: WixError, message: String) : Exception(message)

/** Immutable, fully resident little-endian WIX offset table. */
class WixIndex private constructor(private val offsets: LongArray, private val wilLength: Long) {
    val imageCount: Int get() = offsets.size

    /** Returns null for a missing/out-of-range image number. */
    fun frameSlice(imageNumber: Int): FrameSlice? {
        if (imageNumber < 0 || imageNumber >= offsets.size) return null
        val start = offsets[imageNumber]
        if (start == 0L) return null
        var next = wilLength
        for (i in imageNumber + 1 until offsets.size) {
            val candidate = offsets[i]
            if (candidate != 0L) { next = candidate; break }
        }
        if (start >= next || next > wilLength) return null
        return FrameSlice(start, next - start)
    }

    data class FrameSlice(val offset: Long, val length: Long)

    companion object {
        fun parse(wixBytes: ByteArray, wilLength: Long): WixIndex {
            if (wilLength < 0 || wixBytes.size % 4 != 0) {
                throw WixIndexException(WixError.INVALID_INDEX_LENGTH, "WIX length must be divisible by four")
            }
            val buffer = ByteBuffer.wrap(wixBytes).order(ByteOrder.LITTLE_ENDIAN)
            val entries = LongArray(wixBytes.size / 4)
            for (i in entries.indices) {
                val value = buffer.int.toLong() and 0xffff_ffffL
                if (value != 0L && value >= wilLength) {
                    throw WixIndexException(WixError.OFFSET_OUT_OF_RANGE, "WIX entry $i offset $value exceeds WIL length $wilLength")
                }
                entries[i] = value
            }
            return WixIndex(entries, wilLength)
        }
    }
}
