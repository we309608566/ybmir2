package com.mir2.res

import android.graphics.Bitmap
import android.graphics.Color
import android.util.Log
import java.io.File
import java.io.RandomAccessFile

data class WilFrameMeta(
    val index: Int,
    val offset: Int,
    val width: Int,
    val height: Int,
    val hotX: Int,
    val hotY: Int
)

data class WilLibrary(
    val file: File,
    val indexFile: File,
    val title: String,
    val imageCount: Int,
    val colorCount: Int,
    val btVersion: Int,
    val palette: IntArray,
    val offsets: IntArray
)

/**
 * Classic Mir2 WIL/WIX reader. WIL contains the palette and frame payloads;
 * WIX contains the little-endian frame offset table. No WZL/WZX probing occurs.
 */
object Wil {
    private const val TITLE_BYTES = 40
    private const val WIL_HEADER_BYTES = 56
    private const val PALETTE_BYTES = 1024
    private const val MAX_IMAGES = 100_000
    private const val MAX_DIMENSION = 4096

    fun open(wilFile: File, wixFile: File): WilLibrary {
        require(wilFile.isFile) { "WIL missing: ${wilFile.absolutePath}" }
        require(wixFile.isFile) { "WIX missing: ${wixFile.absolutePath}" }
        val header = RandomAccessFile(wilFile, "r").use { raf ->
            require(raf.length() >= WIL_HEADER_BYTES + PALETTE_BYTES) { "WIL header/palette truncated: ${wilFile.name}" }
            val titleBytes = ByteArray(TITLE_BYTES)
            raf.readFully(titleBytes)
            val title = titleBytes.takeWhile { it.toInt() != 0 }.toByteArray().toString(Charsets.ISO_8859_1)
            val count = readIntLE(raf)
            val colorCount = readIntLE(raf)
            readIntLE(raf) // palette size (reserved by common clients)
            val versionFlag = readIntLE(raf)
            require(count in 1..MAX_IMAGES) { "WIL invalid image count=$count file=${wilFile.name}" }
            require(colorCount in 1..65536) { "WIL invalid color count=$colorCount file=${wilFile.name}" }
            val btVersion = if (versionFlag == 0) 1 else 0
            val paletteBytes = ByteArray(PALETTE_BYTES)
            raf.readFully(paletteBytes)
            val palette = IntArray(256) { i ->
                val p = i * 4
                val b = paletteBytes[p].toInt() and 0xff
                val g = paletteBytes[p + 1].toInt() and 0xff
                val r = paletteBytes[p + 2].toInt() and 0xff
                Color.argb(if (i == 0) 0 else 255, r, g, b)
            }
            Triple(title, Triple(count, colorCount, btVersion), palette)
        }
        val (title, fields, palette) = header
        val (count, colorCount, btVersion) = fields
        val offsets = readWix(wixFile, count, btVersion)
        RandomAccessFile(wilFile, "r").use { raf ->
            offsets.forEachIndexed { i, offset ->
                if (offset == 0) return@forEachIndexed
                require(offset >= WIL_HEADER_BYTES + PALETTE_BYTES && offset.toLong() + 8L <= raf.length()) {
                    "WIX frame offset invalid index=$i offset=$offset file=${wixFile.name}"
                }
            }
        }
        return WilLibrary(wilFile, wixFile, title, count, colorCount, btVersion, palette, offsets)
    }

    private fun readWix(file: File, expectedCount: Int, btVersion: Int): IntArray {
        RandomAccessFile(file, "r").use { raf ->
            require(raf.length() >= 44) { "WIX header truncated: ${file.name}" }
            val magic = ByteArray(5)
            raf.readFully(magic)
            val isIndexLibrary = String(magic, Charsets.ISO_8859_1) == "#INDX"
            val countOffset = if (isIndexLibrary) 44L else 41L
            raf.seek(countOffset)
            val count = readIntLE(raf)
            require(count == expectedCount) {
                "WIX/WIL image count mismatch wix=$count wil=$expectedCount file=${file.name}"
            }
            val hasVersionWord = !isIndexLibrary && btVersion == 0
            val offsetsStart = countOffset + 4L + if (hasVersionWord) 4L else 0L
            require(offsetsStart + count.toLong() * 4L <= raf.length()) {
                "WIX offset table truncated file=${file.name} count=$count"
            }
            raf.seek(offsetsStart)
            return IntArray(count) {
                val offset = readIntLE(raf)
                require(offset >= 0) { "WIX negative offset index=$it value=$offset file=${file.name}" }
                offset
            }
        }
    }

    fun decode(library: WilLibrary, frameIndex: Int): Bitmap? {
        if (frameIndex !in library.offsets.indices) return null
        val offset = library.offsets[frameIndex]
        if (offset == 0) return null
        return try {
            RandomAccessFile(library.file, "r").use { raf ->
                raf.seek(offset.toLong())
                val width = readShortLE(raf)
                val height = readShortLE(raf)
                val hotX = readShortLE(raf)
                val hotY = readShortLE(raf)
                if (library.btVersion == 0) readIntLE(raf)
                require(width in 1..MAX_DIMENSION && height in 1..MAX_DIMENSION) {
                    "WIL invalid frame dimensions index=$frameIndex ${width}x$height"
                }
                val bpp = if (library.colorCount > 256) 16 else 8
                val rowBytes = (((width * bpp) + 31) / 32) * 4
                val byteCount = rowBytes.toLong() * height
                require(byteCount in 1..(64L * 1024 * 1024) && raf.filePointer + byteCount <= raf.length()) {
                    "WIL frame payload truncated index=$frameIndex"
                }
                val raw = ByteArray(byteCount.toInt())
                raf.readFully(raw)
                val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                val pixels = IntArray(width * height)
                for (y in 0 until height) {
                    val sourceY = height - 1 - y
                    val row = sourceY * rowBytes
                    for (x in 0 until width) {
                        pixels[y * width + x] = if (bpp == 8) {
                            library.palette[raw[row + x].toInt() and 0xff]
                        } else {
                            val at = row + x * 2
                            val value = (raw[at].toInt() and 0xff) or ((raw[at + 1].toInt() and 0xff) shl 8)
                            if (value == 0) Color.TRANSPARENT else {
                                val r = ((value ushr 11) and 0x1f) * 255 / 31
                                val g = ((value ushr 5) and 0x3f) * 255 / 63
                                val b = (value and 0x1f) * 255 / 31
                                Color.rgb(r, g, b)
                            }
                        }
                    }
                }
                bitmap.setPixels(pixels, 0, width, 0, 0, width, height)
                bitmap
            }
        } catch (t: Throwable) {
            Log.e(TAG, "WIL decode failed file=${library.file.name} frame=$frameIndex", t)
            null
        }
    }

    fun frameMeta(library: WilLibrary, frameIndex: Int): WilFrameMeta? {
        if (frameIndex !in library.offsets.indices) return null
        val offset = library.offsets[frameIndex]
        if (offset == 0) return null
        return try {
            RandomAccessFile(library.file, "r").use { raf ->
                raf.seek(offset.toLong())
                val w = readShortLE(raf); val h = readShortLE(raf)
                val x = readShortLE(raf); val y = readShortLE(raf)
                if (w !in 1..MAX_DIMENSION || h !in 1..MAX_DIMENSION) null
                else WilFrameMeta(frameIndex, offset, w, h, x, y)
            }
        } catch (_: Throwable) { null }
    }

    private fun readShortLE(raf: RandomAccessFile): Int {
        val a = raf.read(); val b = raf.read()
        require(a >= 0 && b >= 0) { "Unexpected EOF in WIL frame header" }
        return (a or (b shl 8)).toShort().toInt()
    }

    private fun readIntLE(raf: RandomAccessFile): Int {
        val a = raf.read(); val b = raf.read(); val c = raf.read(); val d = raf.read()
        require(a >= 0 && b >= 0 && c >= 0 && d >= 0) { "Unexpected EOF in WIL/WIX header" }
        return a or (b shl 8) or (c shl 16) or (d shl 24)
    }

    private const val TAG = "Mir2Wil"
}
