package com.mir.mobile.graphics

import android.graphics.Bitmap
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.Inflater

/**
 * WIL reader paired with the legacy 44-byte-title WIX index.
 * Header: title[44], imageCount, colorCount, paletteSize, RGB palette.
 * Frame header: width, height, x, y, compressedLength; zlib/Deflate 8bpp data follows.
 * When the decoded payload contains two image-sized planes, the second plane is the
 * independent 8bpp shadow-alpha mask. No Crystal .Lib GZIP/ARGB decoding is used here.
 */
class WilReader private constructor(
    private val wilFile: File,
    val wix: WixReader,
    val palette: IntArray,
    private val compressed: Boolean,
    private val dataStart: Long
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
            require(offset >= dataStart) {
                "WIL frame $index has an empty or invalid offset: $offset (data starts at $dataStart)"
            }
            require(offset + 8L <= input.length()) { "WIL frame header outside file at $offset" }
            input.seek(offset)
            val header = ByteArray(8)
            input.readFully(header)
            val h = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
            val width = h.short.toInt() and 0xffff
            val height = h.short.toInt() and 0xffff
            val x = h.short.toInt()
            val y = h.short.toInt()
            require(width in 1..4096 && height in 1..4096) { "Invalid WIL frame size ${width}x${height}" }
            val pixelCountLong = width.toLong() * height.toLong()
            require(pixelCountLong <= 16L * 1024L * 1024L) { "WIL frame exceeds pixel limit" }
            val pixelCount = pixelCountLong.toInt()

            val payloadLength: Int
            val payloadOffset: Long
            if (compressed) {
                require(offset + 12L <= input.length()) { "Truncated compressed WIL frame header" }
                payloadLength = readIntLE(input)
                payloadOffset = offset + 12L
            } else {
                val nextOffset = if (index + 1 < wix.imageCount) wix.offsetOf(index + 1) else input.length()
                payloadLength = pixelCount
                payloadOffset = offset + 8L
                require(payloadOffset + payloadLength <= nextOffset) { "Truncated raw WIL frame" }
            }
            require(payloadLength in 1..(64 * 1024 * 1024)) { "Invalid WIL payload length $payloadLength" }
            require(payloadOffset + payloadLength <= input.length()) { "WIL payload outside file" }
            val payload = ByteArray(payloadLength)
            input.seek(payloadOffset)
            input.readFully(payload)
            val decoded = if (compressed) inflate(payload, pixelCount * 2) else payload
            require(decoded.size == pixelCount || decoded.size == pixelCount * 2) {
                "Invalid WIL plane data: expected $pixelCount or ${pixelCount * 2} bytes, got ${decoded.size}"
            }

            val colors = IntArray(pixelCount)
            for (i in colors.indices) {
                val colorIndex = decoded[i].toInt() and 0xff
                colors[i] = palette[colorIndex]
            }
            val bitmap = Bitmap.createBitmap(colors, width, height, Bitmap.Config.ARGB_8888)
            val shadow = if (decoded.size == pixelCount * 2) {
                val alpha = IntArray(pixelCount)
                for (i in alpha.indices) {
                    val a = decoded[pixelCount + i].toInt() and 0xff
                    alpha[i] = (a shl 24) or 0x00FFFFFF
                }
                Bitmap.createBitmap(alpha, width, height, Bitmap.Config.ARGB_8888)
            } else null
            return Frame(bitmap, x, y, width, height, shadow)
        }
    }

    private fun readIntLE(input: RandomAccessFile): Int {
        val bytes = ByteArray(4)
        input.readFully(bytes)
        return ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).int
    }

    private fun inflate(data: ByteArray, maxExpected: Int): ByteArray {
        val inflater = Inflater()
        val output = ByteArrayOutputStream(maxExpected.coerceAtMost(1024 * 1024))
        val chunk = ByteArray(8192)
        try {
            inflater.setInput(data)
            while (!inflater.finished()) {
                val count = inflater.inflate(chunk)
                if (count > 0) {
                    require(output.size().toLong() + count <= maxExpected.toLong()) {
                        "WIL decompressed payload exceeds two 8bpp planes"
                    }
                    output.write(chunk, 0, count)
                } else {
                    if (inflater.needsInput() || inflater.needsDictionary()) break
                    error("WIL Deflate stream made no progress")
                }
            }
            require(inflater.finished()) { "Incomplete WIL zlib/Deflate stream" }
            return output.toByteArray()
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
                val actualPaletteBytes = if (paletteSize == 0) colorCount * 3 else paletteSize
                require(actualPaletteBytes >= colorCount * 3 && actualPaletteBytes <= 4096) {
                    "Invalid WIL RGB palette byte count $actualPaletteBytes"
                }
                require(56L + actualPaletteBytes <= input.length()) { "WIL palette outside file" }
                input.seek(56L)
                val bytes = ByteArray(actualPaletteBytes)
                input.readFully(bytes)
                val palette = IntArray(256)
                for (i in 0 until colorCount) {
                    val p = i * 3
                    val red = bytes[p].toInt() and 0xff
                    val green = bytes[p + 1].toInt() and 0xff
                    val blue = bytes[p + 2].toInt() and 0xff
                    palette[i] = (0xff shl 24) or (red shl 16) or (green shl 8) or blue
                }
                val dataStart = 56L + actualPaletteBytes
                // Reject corrupt non-empty offsets before any frame is requested. Zero
                // entries are retained as empty slots and fail locally when decoded.
                wix.offsets().forEachIndexed { index, offset ->
                    if (offset != 0L) require(offset >= dataStart && offset < input.length()) {
                        "WIX image $index points into WIL header/palette or beyond file: $offset"
                    }
                }
                return WilReader(wilFile, wix, palette, compressed, dataStart)
            }
        }

        private fun readIntLE(input: RandomAccessFile): Int {
            val bytes = ByteArray(4)
            input.readFully(bytes)
            return ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).int
        }
    }
}
