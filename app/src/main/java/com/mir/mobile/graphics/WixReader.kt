package com.mir.mobile.graphics

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset

/**
 * Reader for the legacy 44-byte-title WIX index layout:
 * title[44], signed little-endian count[4], then count unsigned LE offsets[4].
 *
 * This reads only the index. WIL frame records and pixel payloads are not decoded here.
 */
class WixReader private constructor(
    val title: String,
    private val positions: LongArray
) {
    val imageCount: Int get() = positions.size

    fun offsetOf(index: Int): Long {
        require(index in positions.indices) { "WIX image index out of range: $index" }
        return positions[index]
    }

    fun offsets(): LongArray = positions.copyOf()

    companion object {
        private const val TITLE_SIZE = 44L
        private const val COUNT_SIZE = 4L
        private const val HEADER_SIZE = TITLE_SIZE + COUNT_SIZE
        private const val OFFSET_SIZE = 4L
        private val TITLE_CHARSET: Charset = Charsets.ISO_8859_1

        @JvmStatic
        @JvmOverloads
        fun read(wixFile: File, wilFileLength: Long? = null): WixReader {
            require(wilFileLength == null || wilFileLength >= 0L) {
                "WIL file length must not be negative"
            }
            RandomAccessFile(wixFile, "r").use { input ->
                val fileLength = input.length()
                require(fileLength >= HEADER_SIZE) {
                    "Invalid WIX: $fileLength bytes is smaller than $HEADER_SIZE-byte header"
                }

                val titleBytes = ByteArray(TITLE_SIZE.toInt())
                input.readFully(titleBytes)
                val terminator = titleBytes.indexOf(0)
                val titleLength = if (terminator >= 0) terminator else titleBytes.size
                val title = String(titleBytes, 0, titleLength, TITLE_CHARSET).trimEnd()

                val countBytes = ByteArray(COUNT_SIZE.toInt())
                input.readFully(countBytes)
                val count = ByteBuffer.wrap(countBytes).order(ByteOrder.LITTLE_ENDIAN).int
                require(count >= 0) { "Invalid WIX: negative image count $count" }

                val expectedLength = HEADER_SIZE + count.toLong() * OFFSET_SIZE
                require(expectedLength == fileLength) {
                    "Invalid WIX: count=$count requires $expectedLength bytes, actual=$fileLength"
                }

                val positions = LongArray(count)
                val offsetBytes = ByteArray(OFFSET_SIZE.toInt())
                repeat(count) { index ->
                    input.readFully(offsetBytes)
                    val signed = ByteBuffer.wrap(offsetBytes).order(ByteOrder.LITTLE_ENDIAN).int
                    val offset = signed.toLong() and 0xFFFF_FFFFL
                    if (wilFileLength != null) {
                        require(offset < wilFileLength) {
                            "Invalid WIX: image $index offset $offset exceeds WIL length $wilFileLength"
                        }
                    }
                    positions[index] = offset
                }
                return WixReader(title, positions)
            }
        }
    }
}
