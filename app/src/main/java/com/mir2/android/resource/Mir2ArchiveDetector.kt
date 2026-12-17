package com.mir2.android.resource

import com.mir2.core.resource.WilFrameDecoder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.InflaterInputStream

internal enum class Mir2ArchiveKind { WIL, WIX, UNKNOWN }

internal data class DetectedArchive(val kind: Mir2ArchiveKind, val bytes: ByteArray)

/** Detects compression by zlib CMF/FLG bytes, then identifies the decompressed payload. */
internal object Mir2ArchiveDetector {
    private const val MAX_INFLATED_BYTES = 256L * 1024L * 1024L
    private const val MAX_WIX_ENTRIES = 4_000_000

    fun decodeContainer(source: ByteArray): DetectedArchive {
        val payload = if (isZlib(source)) inflate(source) else source
        return DetectedArchive(classify(payload), payload)
    }

    private fun isZlib(bytes: ByteArray): Boolean {
        if (bytes.size < 2) return false
        return (bytes[0].toInt() and 0xff) == 0x78 &&
            (bytes[1].toInt() and 0xff) in setOf(0x01, 0x9c, 0xda)
    }

    private fun inflate(source: ByteArray): ByteArray {
        val output = ByteArrayOutputStream()
        InflaterInputStream(ByteArrayInputStream(source)).use { input ->
            val buffer = ByteArray(8192)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                if (output.size().toLong() + n > MAX_INFLATED_BYTES) {
                    throw IllegalArgumentException("zlib payload exceeds 256 MiB safety limit")
                }
                output.write(buffer, 0, n)
            }
        }
        return output.toByteArray()
    }

    private fun classify(bytes: ByteArray): Mir2ArchiveKind {
        if (looksLikeWix(bytes)) return Mir2ArchiveKind.WIX
        return try {
            // A WIL payload is accepted only if its first frame header, palette and
            // complete RLE stream decode to exactly width*height pixels.
            WilFrameDecoder.decode(bytes, 0, bytes.size)
            Mir2ArchiveKind.WIL
        } catch (_: Exception) {
            Mir2ArchiveKind.UNKNOWN
        }
    }

    private fun looksLikeWix(bytes: ByteArray): Boolean {
        if (bytes.size < 44) return false
        val titleVisible = bytes.copyOfRange(0, 40).any {
            (it.toInt() and 0xff) in 0x20..0x7e
        }
        if (!titleVisible) return false
        val count = (bytes[40].toLong() and 0xff) or
            ((bytes[41].toLong() and 0xff) shl 8) or
            ((bytes[42].toLong() and 0xff) shl 16) or
            ((bytes[43].toLong() and 0xff) shl 24)
        return count in 1..MAX_WIX_ENTRIES.toLong() &&
            44L + count * 4L == bytes.size.toLong()
    }
}
