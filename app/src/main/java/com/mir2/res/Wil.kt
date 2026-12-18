package com.mir2.res

import android.graphics.Bitmap
import android.util.Log
import java.io.File
import java.io.RandomAccessFile

data class WilFrameMeta(val index: Int, val offset: Int, val width: Int, val height: Int, val hotX: Int, val hotY: Int)

data class WilLibrary(
    val file: File,
    val indexFile: File,
    val title: String,
    val imageCount: Int,
    val colorCount: Int,
    val btVersion: Int,
    val palette: IntArray,
    val offsets: IntArray,
    val dataStart: Long
)

/** Classic Mir2 WIL/WIX pair reader. It deliberately has no WZL/WZX fallback. */
object Wil {
    private const val PALETTE_BYTES = 256 * 4
    private const val MAX_IMAGES = 100_000
    private const val MAX_DIMENSION = 4096
    private const val MAX_FRAME_BYTES = 64 * 1024 * 1024

    fun open(wilFile: File, wixFile: File): WilLibrary {
        require(wilFile.isFile) { "WIL missing: ${wilFile.absolutePath}" }
        require(wixFile.isFile) { "WIX missing: ${wixFile.absolutePath}" }
        data class Header(val title: String, val count: Int, val colors: Int, val version: Int, val palette: IntArray, val dataStart: Long)
        val h = RandomAccessFile(wilFile, "r").use { raf ->
            require(raf.length() >= 5 + 36 + 12 + PALETTE_BYTES) { "WIL header/palette truncated: ${wilFile.name}" }
            val magicBytes = ByteArray(5)
            raf.readFully(magicBytes)
            val magic = String(magicBytes, Charsets.ISO_8859_1)
            val isImageLibrary = magic == "#ILIB"
            val title: String
            val count: Int
            val colorCount: Int
            val btVersion: Int
            if (isImageLibrary) {
                raf.seek(40L)
                val flag = readIntLE(raf)
                count = readIntLE(raf)
                colorCount = readIntLE(raf)
                readIntLE(raf) // palette size
                btVersion = if (flag == 0) 0 else 1
                title = "#ILIB"
            } else {
                val titleBytes = ByteArray(36)
                raf.readFully(titleBytes)
                title = (magicBytes + titleBytes).takeWhile { it.toInt() != 0 }.toByteArray().toString(Charsets.ISO_8859_1)
                count = readIntLE(raf)
                colorCount = readIntLE(raf)
                readIntLE(raf) // palette size
                val versionFlag = readIntLE(raf)
                btVersion = if (versionFlag == 0) 1 else 0
                if (btVersion == 1) raf.seek(raf.filePointer - 4L)
            }
            require(count in 1..MAX_IMAGES) { "WIL invalid image count=$count file=${wilFile.name}" }
            require(colorCount in 1..65536) { "WIL invalid color count=$colorCount file=${wilFile.name}" }
            val dataStart = raf.filePointer + PALETTE_BYTES
            require(dataStart <= raf.length()) { "WIL palette truncated: ${wilFile.name}" }
            val rawPalette = ByteArray(PALETTE_BYTES)
            raf.readFully(rawPalette)
            val palette = IntArray(256) { i ->
                val p = i * 4
                argb(if (i == 0) 0 else 255,
                    rawPalette[p + 2].toInt() and 0xff,
                    rawPalette[p + 1].toInt() and 0xff,
                    rawPalette[p].toInt() and 0xff)
            }
            Header(title, count, colorCount, btVersion, palette, dataStart)
        }
        val offsets = readWix(wixFile, h.count, h.version)
        RandomAccessFile(wilFile, "r").use { raf ->
            offsets.forEachIndexed { i, offset ->
                if (offset == 0) return@forEachIndexed
                require(offset.toLong() >= h.dataStart && offset.toLong() + 8L <= raf.length()) {
                    "WIX frame offset invalid index=$i offset=$offset file=${wixFile.name}"
                }
            }
        }
        return WilLibrary(wilFile, wixFile, h.title, h.count, h.colors, h.version, h.palette, offsets, h.dataStart)
    }

    private fun readWix(file: File, expectedCount: Int, btVersion: Int): IntArray {
        RandomAccessFile(file, "r").use { raf ->
            require(raf.length() >= 45L) { "WIX header truncated: ${file.name}" }
            val magicBytes = ByteArray(5)
            raf.readFully(magicBytes)
            val isIndexLibrary = String(magicBytes, Charsets.ISO_8859_1) == "#INDX"
            val countOffset = if (isIndexLibrary) 44L else 41L
            raf.seek(countOffset)
            val count = readIntLE(raf)
            require(count == expectedCount) {
                "WIX/WIL image count mismatch wix=$count wil=$expectedCount file=${file.name}"
            }
            if (!isIndexLibrary && btVersion == 0) readIntLE(raf) // explicit version word
            val offsetsStart = raf.filePointer
            require(offsetsStart + count.toLong() * 4L <= raf.length()) {
                "WIX offset table truncated file=${file.name} count=$count"
            }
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
                val width = readShortLE(raf); val height = readShortLE(raf)
                readShortLE(raf)
                readShortLE(raf)
                if (library.btVersion == 0) readIntLE(raf)
                require(width in 1..MAX_DIMENSION && height in 1..MAX_DIMENSION) {
                    "WIL invalid frame dimensions index=$frameIndex ${width}x$height"
                }
                val bpp = if (library.colorCount > 256) 16 else 8
                val rowBytes = (((width * bpp) + 31) / 32) * 4
                val byteCount = rowBytes.toLong() * height
                require(byteCount in 1..MAX_FRAME_BYTES.toLong() && raf.filePointer + byteCount <= raf.length()) {
                    "WIL frame payload truncated/oversized index=$frameIndex"
                }
                val raw = ByteArray(byteCount.toInt())
                raf.readFully(raw)
                val pixels = decodePixels(library, width, height, raw)
                Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
                    setPixels(pixels, 0, width, 0, 0, width, height)
                }
            }
        } catch (t: Throwable) {
            Log.e(TAG, "WIL decode failed file=${library.file.name} frame=$frameIndex", t)
            null
        }
    }

    internal fun decodePixels(library: WilLibrary, width: Int, height: Int, raw: ByteArray): IntArray {
        require(width in 1..MAX_DIMENSION && height in 1..MAX_DIMENSION)
        val bpp = if (library.colorCount > 256) 16 else 8
        val rowBytes = (((width * bpp) + 31) / 32) * 4
        require(raw.size.toLong() == rowBytes.toLong() * height) {
            "WIL pixel payload size mismatch expected=${rowBytes * height} actual=${raw.size}"
        }
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            val srcRow = (height - 1 - y) * rowBytes
            for (x in 0 until width) {
                pixels[y * width + x] = if (bpp == 8) {
                    library.palette[raw[srcRow + x].toInt() and 0xff]
                } else {
                    val at = srcRow + x * 2
                    val value = (raw[at].toInt() and 0xff) or ((raw[at + 1].toInt() and 0xff) shl 8)
                    if (value == 0) 0 else {
                        val red = ((value ushr 11) and 0x1f) * 255 / 31
                        val green = ((value ushr 5) and 0x3f) * 255 / 63
                        val blue = (value and 0x1f) * 255 / 31
                        argb(255, red, green, blue)
                    }
                }
            }
        }
        return pixels
    }

    fun frameMeta(library: WilLibrary, frameIndex: Int): WilFrameMeta? {
        if (frameIndex !in library.offsets.indices) return null
        val offset = library.offsets[frameIndex]
        if (offset == 0) return null
        return try {
            RandomAccessFile(library.file, "r").use { raf ->
                raf.seek(offset.toLong())
                val width = readShortLE(raf); val height = readShortLE(raf)
                val hotX = readShortLE(raf); val hotY = readShortLE(raf)
                if (library.btVersion == 0) readIntLE(raf)
                if (width !in 1..MAX_DIMENSION || height !in 1..MAX_DIMENSION) null
                else WilFrameMeta(frameIndex, offset, width, height, hotX, hotY)
            }
        } catch (_: Throwable) { null }
    }

    private fun argb(alpha: Int, red: Int, green: Int, blue: Int): Int =
        ((alpha and 0xff) shl 24) or ((red and 0xff) shl 16) or
            ((green and 0xff) shl 8) or (blue and 0xff)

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
