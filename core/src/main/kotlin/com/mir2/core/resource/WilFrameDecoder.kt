package com.mir2.core.resource

import java.nio.ByteBuffer
import java.nio.ByteOrder

enum class WilDecodeError(val code: Int) {
    INVALID_SLICE(1001), HEADER_TOO_SHORT(1002), INVALID_DIMENSIONS(1003),
    PALETTE_TRUNCATED(1004), INVALID_PALETTE(1005), RLE_TRUNCATED(1006),
    RLE_OVERRUN(1007), PIXEL_COUNT_MISMATCH(1008)
}

class WilDecodeException(val error: WilDecodeError, message: String) : Exception(message)

data class WilFrame(
    val width: Int,
    val height: Int,
    val anchorX: Int,
    val anchorY: Int,
    val shadow: Int,
    val argb: IntArray
)

/**
 * Decodes one WIX-bounded WIL frame.
 * Frame header: int16 width/height/anchorX/anchorY, uint8 shadow, uint8 paletteCount.
 * Palette: 256 BGRA entries (4 bytes each); palette index zero is transparent.
 * RLE is row-bounded: high bit clear skips transparent pixels, high bit set repeats
 * the following palette index. No read may cross the supplied frame slice.
 */
object WilFrameDecoder {
    fun decode(
        bytes: ByteArray,
        offset: Int = 0,
        length: Int = bytes.size - offset,
        externalPalette: IntArray? = null
    ): WilFrame {
        if (offset < 0 || length < 0 || offset.toLong() + length > bytes.size) {
            fail(WilDecodeError.INVALID_SLICE, "invalid frame slice")
        }
        if (length < FRAME_HEADER_BYTES) {
            fail(WilDecodeError.HEADER_TOO_SHORT, "frame header requires $FRAME_HEADER_BYTES bytes")
        }

        val input = ByteBuffer.wrap(bytes, offset, length).slice().order(ByteOrder.LITTLE_ENDIAN)
        val width = input.short.toInt()
        val height = input.short.toInt()
        val anchorX = input.short.toInt()
        val anchorY = input.short.toInt()
        val shadow = input.get().toInt() and 0xff
        val paletteCount = input.get().toInt() and 0xff

        if (width <= 0 || height <= 0 || width > MAX_DIMENSION || height > MAX_DIMENSION) {
            fail(WilDecodeError.INVALID_DIMENSIONS, "invalid dimensions ${width}x${height}")
        }
        val pixelCountLong = width.toLong() * height.toLong()
        if (pixelCountLong > MAX_PIXELS) fail(WilDecodeError.INVALID_DIMENSIONS, "frame too large")
        val pixelCount = pixelCountLong.toInt()

        // paletteCount is retained as header metadata. The original frame palette
        // occupies a fixed 256-entry BGRA table; an external table is only a fallback
        // for legacy frames whose paletteCount is zero and whose slice omits the table.
        val paletteBytes = PALETTE_ENTRIES * PALETTE_ENTRY_BYTES
        val palette: IntArray
        if (input.remaining() >= paletteBytes) {
            palette = IntArray(PALETTE_ENTRIES)
            for (i in 0 until PALETTE_ENTRIES) {
                val b = input.get().toInt() and 0xff
                val g = input.get().toInt() and 0xff
                val r = input.get().toInt() and 0xff
                val a = input.get().toInt() and 0xff
                palette[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
            }
            palette[0] = 0
        } else if (paletteCount == 0 && externalPalette != null && externalPalette.size >= PALETTE_ENTRIES) {
            palette = externalPalette.copyOf(PALETTE_ENTRIES)
            palette[0] = 0
        } else {
            fail(WilDecodeError.PALETTE_TRUNCATED, "256-entry BGRA palette missing")
        }

        val pixels = IntArray(pixelCount)
        var position = 0
        while (position < pixelCount) {
            if (!input.hasRemaining()) fail(WilDecodeError.RLE_TRUNCATED, "RLE ended before image was filled")
            val ctrl = input.get().toInt() and 0xff
            val run = (ctrl and 0x7f) + 1
            val remainingInRow = width - (position % width)
            if (run > remainingInRow || run > pixelCount - position) {
                fail(WilDecodeError.RLE_OVERRUN, "RLE run crosses row or image boundary")
            }
            if ((ctrl and 0x80) == 0) {
                // Transparent run: IntArray is zero-initialized.
                position += run
            } else {
                if (!input.hasRemaining()) fail(WilDecodeError.RLE_TRUNCATED, "repeat palette index missing")
                val index = input.get().toInt() and 0xff
                val color = if (index == 0) 0 else palette[index]
                java.util.Arrays.fill(pixels, position, position + run, color)
                position += run
            }
        }
        if (position != pixelCount) {
            fail(WilDecodeError.PIXEL_COUNT_MISMATCH, "decoded $position pixels, expected $pixelCount")
        }
        return WilFrame(width, height, anchorX, anchorY, shadow, pixels)
    }

    private fun fail(error: WilDecodeError, message: String): Nothing =
        throw WilDecodeException(error, "${error.name}: $message")

    private const val FRAME_HEADER_BYTES = 10
    private const val PALETTE_ENTRIES = 256
    private const val PALETTE_ENTRY_BYTES = 4
    private const val MAX_DIMENSION = 8192
    private const val MAX_PIXELS = 16L * 1024L * 1024L
}
