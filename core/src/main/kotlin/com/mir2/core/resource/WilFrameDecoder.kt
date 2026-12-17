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
    /** ARGB_8888 pixels; palette index zero is always transparent. */
    val argb: IntArray
)

/**
 * Decoder for the explicitly specified 12-byte WIL frame header and row RLE.
 * The caller must pass exactly one WIX-bounded frame slice; this decoder never
 * reads beyond [offset, offset + length).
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
        if (length < 14) fail(WilDecodeError.HEADER_TOO_SHORT, "frame header requires 14 bytes")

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
        val pixelCount = width.toLong() * height.toLong()
        if (pixelCount > MAX_PIXELS) fail(WilDecodeError.INVALID_DIMENSIONS, "frame too large")

        val paletteSize = if (paletteCount == 0) 256 else paletteCount
        val palette = if (paletteCount == 0) {
            externalPalette ?: DEFAULT_PALETTE
        } else {
            if (paletteCount > 256 || input.remaining() < paletteCount * 3) {
                fail(WilDecodeError.PALETTE_TRUNCATED, "palette bytes missing")
            }
            IntArray(256).also { colors ->
                for (i in 0 until paletteCount) {
                    val r = input.get().toInt() and 0xff
                    val g = input.get().toInt() and 0xff
                    val b = input.get().toInt() and 0xff
                    colors[i] = (0xff shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
        }
        if (palette.size < 256) fail(WilDecodeError.INVALID_PALETTE, "palette must contain 256 entries")

        val pixels = IntArray(pixelCount.toInt())
        var sourcePixels = 0
        var cursor = 0
        while (sourcePixels < pixelCount.toInt()) {
            if (!input.hasRemaining()) fail(WilDecodeError.RLE_TRUNCATED, "RLE ended before image was filled")
            val ctrl = input.get().toInt() and 0xff
            val run = (ctrl and 0x7f) + 1
            if (run > width - (sourcePixels % width)) {
                fail(WilDecodeError.RLE_OVERRUN, "RLE run crosses row boundary")
            }
            if ((ctrl and 0x80) == 0) {
                sourcePixels += run // transparent skip; IntArray is initially zero
            } else {
                if (!input.hasRemaining()) fail(WilDecodeError.RLE_TRUNCATED, "repeat value missing")
                val index = input.get().toInt() and 0xff
                if (index >= paletteSize) fail(WilDecodeError.INVALID_PALETTE, "pixel index $index exceeds palette size $paletteSize")
                val color = if (index == 0) 0 else palette[index] or (0xff shl 24)
                repeat(run) { pixels[cursor++] = color }
                sourcePixels += run
            }
            if (cursor < sourcePixels) cursor = sourcePixels
        }
        if (sourcePixels != pixelCount.toInt()) {
            fail(WilDecodeError.PIXEL_COUNT_MISMATCH, "decoded $sourcePixels pixels, expected $pixelCount")
        }
        // The specified shadow flag is retained as metadata. Its visual outline
        // algorithm is intentionally left to the renderer; no undocumented effect is invented.
        return WilFrame(width, height, anchorX, anchorY, shadow, pixels)
    }

    private fun fail(error: WilDecodeError, message: String): Nothing =
        throw WilDecodeException(error, "${error.name}: $message")

    private const val MAX_DIMENSION = 8192
    private const val MAX_PIXELS = 16L * 1024L * 1024L

    /** Safe neutral fallback palette; index zero remains transparent. */
    val DEFAULT_PALETTE: IntArray = IntArray(256) { i ->
        if (i == 0) 0 else (0xff shl 24) or (i shl 16) or (i shl 8) or i
    }
}
