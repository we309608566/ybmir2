package com.mir2.res

import android.graphics.Bitmap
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

/** Decodes Shanda WZL indexed, RGB565, BGR24 and BGRA32 frames from compressed or raw payloads. */
object PicDecoder {
    private val palette = intArrayOf(0, -8388608, -16744448, -8355840, -16777088, -8388480, -16744320, -4144960, -11173737, -6440504, -8686733, -13817559, -10857902, -10266022, -12437191, -14870504, -15200240, -14084072, -15726584, -886415, -2005153, -42406, -52943, -2729390, -7073792, -7067368, -13039616, -9236480, -4909056, -4365486, -12445680, -21863, -10874880, -9225943, -5944783, -7046285, -4369871, -11394800, -8703720, -13821936, -7583183, -7067392, -4378368, -3771566, -9752296, -3773630, -3257856, -5938375, -10866408, -14020608, -15398912, -12969984, -16252928, -14090240, -11927552, -6488064, -2359296, -2228224, -327680, -6524078, -7050422, -9221591, -11390696, -7583208, -7846895, -11919104, -14608368, -2714534, -3773663, -1086720, -35072, -5925756, -12439263, -15200248, -14084088, -14610432, -13031144, -7576775, -12441328, -9747944, -8697320, -7058944, -7568261, -9739430, -11910599, -14081768, -12175063, -4872812, -8688806, -3231340, -5927821, -7572646, -4877197, -2710157, -1071798, -1063284, -8690878, -9742791, -4352934, -10274560, -2701651, -11386327, -7052520, -1059155, -5927837, -10266038, -4348549, -10862056, -4355023, -13291223, -7043997, -8688822, -5927846, -10859991, -6522055, -12439280, -1069791, -15200256, -14081792, -6526208, -7044006, -11386344, -9741783, -8690911, -6522079, -2185984, -10857927, -13555440, -3228293, -10266055, -7044022, -3758807, -15688680, -12415926, -13530046, -15690711, -16246768, -16246760, -16242416, -15187415, -5917267, -9735309, -15193815, -15187382, -13548982, -10238242, -12263937, -7547153, -9213127, -532935, -528500, -530688, -9737382, -10842971, -12995089, -11887410, -13531979, -13544853, -2171178, -4342347, -7566204, -526370, -16775144, -16246727, -16248791, -16246784, -16242432, -16756059, -16745506, -15718070, -15713941, -15707508, -14591323, -15716006, -15711612, -13544828, -15195855, -11904389, -11375707, -14075549, -15709474, -14079711, -11908551, -14079720, -11908567, -8684734, -6513590, -10855895, -12434924, -13027072, -10921728, -3525332, -9735391, -14077696, -13551344, -13551336, -12432896, -11377896, -10849495, -13546984, -15195904, -15191808, -15189744, -10255286, -9716406, -10242742, -10240694, -10838966, -11891655, -10238390, -10234294, -11369398, -13536471, -10238374, -11354806, -15663360, -15193832, -11892662, -11868342, -16754176, -16742400, -16739328, -16720384, -16716288, -16712960, -11904364, -10259531, -8680234, -9733162, -8943361, -3750194, -7039844, -6515514, -13553351, -14083964, -15204220, -11910574, -11386245, -10265997, -3230217, -7570532, -8969524, -2249985, -1002454, -2162529, -1894477, -1040, -6250332, -8355712, -65536, -16711936, -256, -16776961, -65281, -16711681, -1)

    fun decode(file: File, header: WzlFrameHeader?, bitmapPool: BitmapPool? = null): DecodedPic? {
        if (header == null || header.width == 0 || header.height == 0) return null
        try {
            val bytesPerPixel = bytesPerPixel(header.pixelFormat)
            val rowBytes = header.width * bytesPerPixel
            val paddedStride = ((rowBytes + 3) / 4) * 4
            val packedSize = (rowBytes.toLong() * header.height).toInt()
            val paddedSize = (paddedStride.toLong() * header.height).toInt()
            val alpha4Size = if (header.pixelFormat == 6 && header.width % 2 == 0) {
                (header.width.toLong() * header.height * 2L + (header.width / 2).toLong() * header.height).toInt()
            } else null
            val validSizes = setOfNotNull(packedSize, paddedSize, alpha4Size)
            val minimumSize = validSizes.minOrNull() ?: error("No valid WZL payload size")
            val maximumSize = validSizes.maxOrNull() ?: error("No valid WZL payload size")
            require(maximumSize <= 64 * 1024 * 1024) {
                "WZL decoded frame too large ${header.width}x${header.height}"
            }
            val raw = readFramePayload(file, header, minimumSize, maximumSize, validSizes)
            val pixels = decodePixels(header, raw)
            val bitmap = bitmapPool?.acquire(header.width, header.height, Bitmap.Config.ARGB_8888)
                ?: Bitmap.createBitmap(header.width, header.height, Bitmap.Config.ARGB_8888)
            bitmap.setPixels(pixels, 0, header.width, 0, 0, header.width, header.height)
            return DecodedPic(bitmap, header.width, header.height, header.offsetX, header.offsetY)
        } catch (t: Throwable) {
            Log.e(TAG, "WZL decode failed file=${file.name} offset=${header.recordOffset}", t)
            return null
        }
    }

    internal fun readFramePayload(
        file: File,
        header: WzlFrameHeader,
        minimumSize: Int,
        maximumSize: Int,
        validSizes: Set<Int> = setOf(minimumSize, maximumSize)
    ): ByteArray {
        require(minimumSize > 0 && maximumSize >= minimumSize)
        return RandomAccessFile(file, "r").use { raf ->
            if (header.compressedSize == 0) {
                val available = if (header.payloadCapacity >= 0) header.payloadCapacity else maximumSize
                val rawSize = when {
                    available in validSizes -> available
                    available >= maximumSize -> maximumSize
                    else -> throw IllegalArgumentException(
                        "WZL raw payload size is not a supported packed/padded layout expected=$validSizes actual=$available file=${file.name}"
                    )
                }
                require(header.payloadOffset + rawSize <= raf.length()) { "WZL raw payload outside file ${file.name}" }
                raf.seek(header.payloadOffset)
                ByteArray(rawSize).also { raf.readFully(it) }
            } else {
                require(header.payloadCapacity < 0 || header.compressedSize <= header.payloadCapacity) {
                    "WZL compressed payload crosses next frame boundary file=${file.name} bytes=${header.compressedSize} capacity=${header.payloadCapacity}"
                }
                require(header.payloadOffset + header.compressedSize <= raf.length()) {
                    "WZL compressed payload outside file ${file.name}"
                }
                raf.seek(header.payloadOffset)
                val compressed = ByteArray(header.compressedSize).also { raf.readFully(it) }
                decompressPayloadRange(compressed, minimumSize, maximumSize)
            }
        }
    }

    private fun bytesPerPixel(pixelFormat: Int): Int = when (pixelFormat) {
        4 -> 1 // 8-bit indexed palette
        5 -> 2 // 16-bit RGB565
        6 -> 3 // 24-bit BGR
        7 -> 4 // 32-bit BGRA
        else -> throw IllegalArgumentException("Unsupported WZL pixel format=$pixelFormat")
    }

    internal fun decompressPayload(compressed: ByteArray, expectedSize: Int): ByteArray =
        decompressPayloadRange(compressed, expectedSize, expectedSize)

    internal fun decompressPayloadRange(compressed: ByteArray, minimumSize: Int, maximumSize: Int): ByteArray {
        require(minimumSize > 0 && maximumSize >= minimumSize)
        val decoded = InflaterInputStream(ByteArrayInputStream(compressed)).use { input ->
            val output = ByteArrayOutputStream(minOf(maximumSize, 8192))
            val buffer = ByteArray(8192)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                output.write(buffer, 0, n)
                require(output.size() <= maximumSize) { "WZL decompression exceeded frame bounds" }
            }
            output.toByteArray()
        }
        require(decoded.size in minimumSize..maximumSize) {
            "WZL decompressed payload size outside range=$minimumSize..$maximumSize actual=${decoded.size}"
        }
        return decoded
    }

    internal fun decodePixels(header: WzlFrameHeader, raw: ByteArray): IntArray {
        val bpp = bytesPerPixel(header.pixelFormat)
        val rowBytes = header.width * bpp
        val paddedStride = ((rowBytes + 3) / 4) * 4
        val packedSize = rowBytes.toLong() * header.height
        val paddedSize = paddedStride.toLong() * header.height
        val alpha4Size = if (header.pixelFormat == 6 && header.width % 2 == 0) {
            header.width.toLong() * header.height * 2L + header.width / 2L * header.height
        } else -1L
        require(header.width > 0 && header.height > 0 &&
            (raw.size.toLong() == packedSize || raw.size.toLong() == paddedSize || raw.size.toLong() == alpha4Size)) {
            "Invalid WZL raw pixel buffer size=${raw.size} frame=${header.width}x${header.height}"
        }
        val alpha4Bit = raw.size.toLong() == alpha4Size
        val stride = when (raw.size.toLong()) {
            packedSize -> rowBytes
            paddedSize -> paddedStride
            else -> rowBytes
        }
        val pixels = IntArray(header.width * header.height)
        for (row in 0 until header.height) {
            val targetY = header.height - 1 - row
            val rowStart = row * stride
            for (x in 0 until header.width) {
                val color = when (header.pixelFormat) {
                    4 -> palette[raw[rowStart + x].toInt() and 0xff]
                    5 -> {
                        val at = rowStart + x * 2
                        val value = (raw[at].toInt() and 0xff) or ((raw[at + 1].toInt() and 0xff) shl 8)
                        val red = (value and 0xF800) ushr 8
                        val green = (value and 0x07E0) ushr 3
                        val blue = (value and 0x001F) shl 3
                        (0xFF000000.toInt() or (red shl 16) or (green shl 8) or blue)
                    }
                    6 -> {
                        if (alpha4Bit) {
                            val pixelIndex = row * header.width + x
                            val at = pixelIndex * 2
                            val value = (raw[at].toInt() and 0xff) or ((raw[at + 1].toInt() and 0xff) shl 8)
                            val red = (value and 0xF800) ushr 8
                            val green = (value and 0x07E0) ushr 3
                            val blue = (value and 0x001F) shl 3
                            val alphaAt = header.width * header.height * 2 + row * (header.width / 2) + x / 2
                            val alphaByte = raw[alphaAt].toInt() and 0xff
                            val alpha = if (x % 2 == 0) (alphaByte ushr 4) * 17 else (alphaByte and 0x0f) * 17
                            (alpha shl 24) or (red shl 16) or (green shl 8) or blue
                        } else {
                            val at = rowStart + x * 3
                            val blue = raw[at].toInt() and 0xff
                            val green = raw[at + 1].toInt() and 0xff
                            val red = raw[at + 2].toInt() and 0xff
                            (0xFF000000.toInt() or (red shl 16) or (green shl 8) or blue)
                        }
                    }
                    7 -> {
                        val at = rowStart + x * 4
                        val blue = raw[at].toInt() and 0xff
                        val green = raw[at + 1].toInt() and 0xff
                        val red = raw[at + 2].toInt() and 0xff
                        val alpha = raw[at + 3].toInt() and 0xff
                        (alpha shl 24) or (red shl 16) or (green shl 8) or blue
                    }
                    else -> error("Unsupported WZL pixel format=${header.pixelFormat}")
                }
                pixels[targetY * header.width + x] = color
            }
        }
        return pixels
    }

    private const val TAG = "Mir2PicDecoder"
}
