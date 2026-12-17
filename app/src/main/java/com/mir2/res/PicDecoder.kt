package com.mir2.res

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import java.io.File
import java.io.RandomAccessFile

data class DecodedPic(val bitmap: Bitmap, val width: Int, val height: Int, val palette: IntArray)

/**
 * Decoder follows the v4-described 16-bit palette + RLE envelope.
 * It fails loudly on malformed data; it never fabricates a successful empty frame.
 */
object PicDecoder {
    fun decode(file: File, dataOffset: Long, bitmapPool: BitmapPool? = null): DecodedPic? {
        try {
            RandomAccessFile(file, "r").use { raf ->
                require(dataOffset >= 0 && dataOffset + 6 <= raf.length()) {
                    "Frame header outside file: ${file.name} offset=$dataOffset"
                }
                raf.seek(dataOffset)
                val width = Wix.readU16LE(raf)
                val height = Wix.readU16LE(raf)
                require(width in 1..4096 && height in 1..4096) {
                    "Invalid frame size ${width}x$height file=${file.name}"
                }
                val paletteCount = Wix.readU16LE(raf)
                require(paletteCount in 1..256) { "Invalid palette count=$paletteCount file=${file.name}" }
                require(raf.filePointer + paletteCount.toLong() * 2L <= raf.length()) {
                    "Palette truncated file=${file.name}"
                }
                val palette = IntArray(paletteCount) {
                    val value = Wix.readU16LE(raf)
                    val b = ((value ushr 10) and 0x1f) * 255 / 31
                    val g = ((value ushr 5) and 0x1f) * 255 / 31
                    val r = (value and 0x1f) * 255 / 31
                    Color.argb(255, r, g, b)
                }
                val pixels = IntArray(width * height)
                var cursor = 0
                val total = pixels.size
                while (cursor < total && raf.filePointer < raf.length()) {
                    val control = raf.read()
                    require(control >= 0) { "RLE EOF file=${file.name}" }
                    val run = control and 0x7f
                    require(run > 0 && cursor + run <= total) {
                        "RLE run invalid len=$run cursor=$cursor total=$total file=${file.name}"
                    }
                    if ((control and 0x80) == 0) {
                        repeat(run) {
                            val index = raf.read()
                            require(index >= 0 && index < palette.size) {
                                "Palette index invalid=$index file=${file.name}"
                            }
                            pixels[cursor++] = palette[index]
                        }
                    } else {
                        cursor += run
                    }
                }
                require(cursor == total) { "RLE pixel data incomplete cursor=$cursor total=$total file=${file.name}" }
                val bitmap = bitmapPool?.acquire(width, height, Bitmap.Config.ARGB_8888)
                    ?: Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                bitmap.setPixels(pixels, 0, width, 0, 0, width, height)
                return DecodedPic(bitmap, width, height, palette)
            }
        } catch (t: Throwable) {
            android.util.Log.e("Mir2PicDecoder", "Decode failed file=${file.name} offset=$dataOffset", t)
            return null
        }
    }
}
