package com.mir2.res

import android.graphics.Bitmap
import android.graphics.Color
import android.util.Log
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.util.zip.InflaterInputStream

data class DecodedPic(
    val bitmap: Bitmap,
    val width: Int,
    val height: Int,
    val offsetX: Int,
    val offsetY: Int
)

/** Decodes Shanda WZL frames: a 16-byte frame header followed by zlib-compressed pixels. */
object PicDecoder {
    private val palette = intArrayOf($pal)

    fun decode(file: File, header: WzlFrameHeader?, bitmapPool: BitmapPool? = null): DecodedPic? {
        if (header == null || header.width == 0 || header.height == 0 || header.compressedSize == 0) return null
        try {
            val compressed = RandomAccessFile(file, "r").use { raf ->
                require(header.payloadOffset + header.compressedSize <= raf.length()) { "WZL payload outside file ${file.name}" }
                raf.seek(header.payloadOffset)
                ByteArray(header.compressedSize).also { raf.readFully(it) }
            }
            val bpp = if (header.is16Bit) 2 else 1
            val rowBytes = header.width * bpp
            val stride = ((rowBytes + 3) / 4) * 4
            val expected = stride.toLong() * header.height
            require(expected in 1..(64L * 1024L * 1024L)) { "WZL decoded frame too large ${header.width}x${header.height}" }
            val pixelsRaw = InflaterInputStream(ByteArrayInputStream(compressed)).use { input ->
                val output = ByteArrayOutputStream(expected.toInt())
                val buffer = ByteArray(8192)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    output.write(buffer, 0, n)
                    require(output.size().toLong() <= expected + 4096L) { "WZL decompression exceeded frame bounds" }
                }
                output.toByteArray()
            }
            require(pixelsRaw.size >= expected) {
                "WZL decompressed bytes truncated expected=$expected actual=${pixelsRaw.size} file=${file.name}"
            }
            val pixels = IntArray(header.width * header.height)
            for (row in 0 until header.height) {
                val y = header.height - 1 - row
                val rowStart = row * stride
                for (x in 0 until header.width) {
                    val color = if (header.is16Bit) {
                        val at = rowStart + x * 2
                        val value = (pixelsRaw[at].toInt() and 0xff) or ((pixelsRaw[at + 1].toInt() and 0xff) shl 8)
                        Color.rgb((value and 0xF800) ushr 8, (value and 0x07E0) ushr 3, (value and 0x001F) shl 3)
                    } else palette[pixelsRaw[rowStart + x].toInt() and 0xff]
                    pixels[y * header.width + x] = color
                }
            }
            val bitmap = bitmapPool?.acquire(header.width, header.height, Bitmap.Config.ARGB_8888)
                ?: Bitmap.createBitmap(header.width, header.height, Bitmap.Config.ARGB_8888)
            bitmap.setPixels(pixels, 0, header.width, 0, 0, header.width, header.height)
            return DecodedPic(bitmap, header.width, header.height, header.offsetX, header.offsetY)
        } catch (t: Throwable) {
            Log.e(TAG, "WZL decode failed file=${file.name} offset=${header.recordOffset}", t)
            return null
        }
    }

    companion object { private const val TAG = "Mir2PicDecoder" }
}
