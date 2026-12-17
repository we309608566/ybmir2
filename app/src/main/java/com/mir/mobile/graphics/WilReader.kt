package com.mir.mobile.graphics

import android.graphics.Bitmap
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.Inflater

/**
 * Legacy Mir2 WIL paired with the 44-byte-title WIX index.
 *
 * Layout implemented from the legacy client structures:
 * WIL header: title[40], imageCount, colorCount, paletteSize, palette.
 * Frame: width, height, x, y, compressedLength; zlib payload follows.
 * The uncompressed path stores pixel bytes immediately after the 8-byte geometry header.
 */
class WilReader private constructor(
    private val wilFile: File,
    val wix: WixReader,
    val palette: IntArray,
    private val compressed: Boolean
) {
    data class Frame(
        val bitmap: Bitmap,
        val x: Int,
        val y: Int,
        val width: Int,
        val height: Int,
        val shadow: Bitmap? = null
    )

    fun decode(index: Int): Frame {
        require(index in 0 until wix.imageCount) { "WIL frame index out of range: $index" }
        RandomAccessFile(wilFile, "r").use { input ->
            val offset = wix.offsetOf(index)
            require(offset + 8L <= input.length()) { "WIL frame header outside file at $offset" }
            input.seek(offset)
            val header = ByteArray(8)
            input.readFully(header)
            val h = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
            val width = h.short.toInt() and 0xffff
            val height = h.short.toInt() and 0xffff
            val x = h.short.toInt()
            val y = h.short.toInt()
            require(width in 1..4096 && height in 1..4096) { "Invalid WIL frame size ${width}x$height" }
            val pixelCount = width.toLong() * height.toLong()
            require(pixelCount <= 16L * 1024L * 1024L) { "WIL frame exceeds pixel limit" }

            val payloadLength: Int
            val payloadOffset: Long
            if (compressed) {
                require(offset + 12L <= input.length()) { "Truncated compressed WIL frame header" }
                payloadLength = readIntLE(input)
                payloadOffset = offset + 12L
            } else {
                // Legacy uncompressed frame data begins after width/height/x/y.
                val nextOffset = if (index + 1 < wix.imageCount) wix.offsetOf(index + 1) else input.length()
                payloadLength = pixelCount.toInt()
                payloadOffset = offset + 8L
                require(payloadOffset + payloadLength <= nextOffset) { "Truncated raw WIL frame" }
            }
            require(payloadLength in 1..(64 * 1024 * 1024)) { "Invalid WIL payload length $payloadLength" }
            require(payloadOffset + payloadLength <= input.length()) { "WIL payload outside file" }
            val payload = ByteArray(payloadLength)
            input.seek(payloadOffset)
            input.readFully(payload)
            val indices = if (compressed) inflate(payload, pixelCount.toInt()) else payload
            require(indices.size >= pixelCount.toInt()) {
                "WIL decoded pixels short: expected $pixelCount, got ${indices.size}"
            }
            val colors = IntArray(pixelCount.toInt())
            for (i in colors.indices) {
                val colorIndex = indices[i].toInt() and 0xff
                colors[i] = palette.getOrElse(colorIndex) { 0x00000000 }
            }
            return Frame(Bitmap.createBitmap(colors, width, height, Bitmap.Config.ARGB_8888), x, y, width, height)
        }
    }

    private fun readIntLE(input: RandomAccessFile): Int {
        val bytes = ByteArray(4)
        input.readFully(bytes)
        return ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).int
    }

    private fun inflate(data: ByteArray, expected: Int): ByteArray {
        val inflater = Inflater()
        try {
            inflater.setInput(data)
            val output = ByteArray(expected)
            var written = 0
            while (!inflater.finished() && written < output.size) {
                val count = inflater.inflate(output, written, output.size - written)
                if (count == 0 && (inflater.needsInput() || inflater.needsDictionary())) break
                written += count
            }
            require(inflater.finished() && written == expected) {
                "Invalid zlib WIL payload: expected $expected bytes, decoded $written"
            }
            return output
        } finally {
            inflater.end()
        }
    }

    companion object {
        fun open(wilFile: File, wixFile: File, compressed: Boolean = true): WilReader {
            require(wilFile.isFile) { "Missing WIL file: ${wilFile.absolutePath}" }
            require(wixFile.isFile) { "Missing WIX file: ${wixFile.absolutePath}" }
            RandomAccessFile(wilFile, "r").use { input ->
                require(input.length() >= 56L) { "WIL header is truncated" }
                input.seek(44L)
                val imageCount = readIntLE(input)
                val colorCount = readIntLE(input)
                val paletteSize = readIntLE(input)
                require(imageCount >= 0 && colorCount in 1..256) { "Invalid WIL header counts" }
                require(paletteSize in 0..4096) { "Invalid WIL palette size $paletteSize" }
                val wix = WixReader.read(wixFile, input.length())
                require(wix.imageCount == imageCount) {
                    "WIL/WIX image count mismatch: WIL=$imageCount WIX=${wix.imageCount}"
                }
                val actualPaletteBytes = if (paletteSize == 0) colorCount * 4 else paletteSize
                require(actualPaletteBytes >= colorCount * 3 && actualPaletteBytes <= 4096) {
                    "Invalid WIL palette byte count $actualPaletteBytes"
                }
                require(56L + actualPaletteBytes <= input.length()) { "WIL palette outside file" }
                input.seek(56L)
                val bytes = ByteArray(actualPaletteBytes)
                input.readFully(bytes)
                val palette = IntArray(256)
                for (i in 0 until colorCount) {
                    val p = i * (if (actualPaletteBytes >= colorCount * 4) 4 else 3)
                    val b = bytes[p].toInt() and 0xff
                    val g = bytes[p + 1].toInt() and 0xff
                    val r = bytes[p + 2].toInt() and 0xff
                    val a = if (actualPaletteBytes >= colorCount * 4) bytes[p + 3].toInt() and 0xff else 0xff
                    palette[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
                }
                return WilReader(wilFile, wix, palette, compressed)
            }
        }

        private fun readIntLE(input: RandomAccessFile): Int {
            val bytes = ByteArray(4)
            input.readFully(bytes)
            return ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).int
        }
    }
}
