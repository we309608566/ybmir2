package com.mir2.res

import java.io.File
import java.io.RandomAccessFile

data class WzlFrameHeader(
    val is16Bit: Boolean,
    val width: Int,
    val height: Int,
    val offsetX: Int,
    val offsetY: Int,
    val compressedSize: Int,
    val recordOffset: Long,
    val payloadOffset: Long,
    val pixelFormat: Int = if (is16Bit) 5 else 4,
    val payloadCapacity: Int = -1
)

data class WzlEntry(val index: Int, val dataOffset: Int, val header: WzlFrameHeader?)
data class WzlLibrary(val file: File, val index: WzxIndex, val entries: List<WzlEntry>)

/** WZL image data is addressed by its companion WZX; each non-empty frame has a 16-byte header. */
object Wzl {
    const val FRAME_HEADER_BYTES = 16
    private const val MAX_DIMENSION = 4096
    private const val MAX_COMPRESSED_BYTES = 64 * 1024 * 1024

    fun open(file: File, index: WzxIndex): WzlLibrary {
        require(file.isFile) { "WZL missing: ${file.absolutePath}" }
        RandomAccessFile(file, "r").use { raf ->
            val sortedOffsets = index.offsets.asSequence().filter { it > 0 }.distinct().sorted().toList()
            val nextOffsetByFrame = sortedOffsets.mapIndexed { i, value ->
                value to (sortedOffsets.getOrNull(i + 1)?.toLong() ?: raf.length())
            }.toMap()
            val entries = index.offsets.mapIndexed { frameIndex, rawOffset ->
                if (rawOffset == 0) {
                    WzlEntry(frameIndex, 0, null)
                } else {
                    val offset = rawOffset.toLong()
                    require(offset + FRAME_HEADER_BYTES <= raf.length()) {
                        "WZL frame header outside file index=$frameIndex offset=$rawOffset file=${file.name}"
                    }
                    raf.seek(offset)
                    val rawPixelFormat = raf.read()
                    require(rawPixelFormat >= 0) { "WZL pixel format missing index=$frameIndex" }
                    // Shanda frame modes: 5=RGB565, 6=BGR24/RGB565+alpha4, 7=BGRA32; other values are indexed 8-bit.
                    val pixelFormat = when (rawPixelFormat) {
                        5, 6, 7 -> rawPixelFormat
                        else -> 4
                    }
                    repeat(3) { require(raf.read() >= 0) { "WZL frame header truncated index=$frameIndex" } }
                    val width = readShortLE(raf)
                    val height = readShortLE(raf)
                    val x = readShortLE(raf)
                    val y = readShortLE(raf)
                    val size = readIntLE(raf)
                    require(width in 0..MAX_DIMENSION && height in 0..MAX_DIMENSION) {
                        "WZL invalid dimensions index=$frameIndex size=${width}x$height file=${file.name}"
                    }
                    require(size in 0..MAX_COMPRESSED_BYTES && offset + FRAME_HEADER_BYTES + size <= raf.length()) {
                        "WZL compressed payload outside file index=$frameIndex size=$size file=${file.name}"
                    }
                    val nextOffset = nextOffsetByFrame[rawOffset] ?: raf.length()
                    val payloadCapacity = (nextOffset - offset - FRAME_HEADER_BYTES).coerceAtLeast(0L)
                    require(payloadCapacity <= MAX_COMPRESSED_BYTES) {
                        "WZL frame region too large index=$frameIndex bytes=$payloadCapacity file=${file.name}"
                    }
                    require(size == 0 || size.toLong() <= payloadCapacity) {
                        "WZL compressed frame overlaps next index entry index=$frameIndex size=$size capacity=$payloadCapacity file=${file.name}"
                    }
                    WzlEntry(frameIndex, rawOffset, WzlFrameHeader(
                        pixelFormat == 5, width, height, x, y, size, offset,
                        offset + FRAME_HEADER_BYTES, pixelFormat, payloadCapacity.toInt()
                    ))
                }
            }
            return WzlLibrary(file, index, entries)
        }
    }

    private fun readShortLE(raf: RandomAccessFile): Int {
        val lo = raf.read()
        val hi = raf.read()
        require(lo >= 0 && hi >= 0) { "Unexpected EOF in WZL frame header" }
        return (lo or (hi shl 8)).toShort().toInt()
    }

    private fun readIntLE(raf: RandomAccessFile): Int {
        val b0 = raf.read(); val b1 = raf.read(); val b2 = raf.read(); val b3 = raf.read()
        require(b0 >= 0 && b1 >= 0 && b2 >= 0 && b3 >= 0) { "Unexpected EOF in WZL frame size" }
        return b0 or (b1 shl 8) or (b2 shl 16) or (b3 shl 24)
    }
}
