package com.mir2.res

import java.io.File
import java.io.RandomAccessFile

data class WixIndex(
    val title: String,
    val versionFlag: Int,
    val offsets: IntArray
) {
    val size: Int get() = offsets.size
    operator fun get(index: Int): Int = offsets[index]
}

object Wix {
    private const val TITLE_BYTES = 40
    private const val INDEX_HEADER_BYTES = 48
    private const val MAX_ENTRIES = 2_000_000

    /** P0 TWMIndexHeader: 40-byte short title, IndexCount, VerFlag, then int32 offsets. */
    fun read(file: File, headerBytes: Int = INDEX_HEADER_BYTES): WixIndex {
        require(file.isFile) { "WIX missing: ${file.absolutePath}" }
        require(headerBytes >= INDEX_HEADER_BYTES) { "WIX header size too small: $headerBytes" }
        RandomAccessFile(file, "r").use { raf ->
            require(raf.length() >= headerBytes) { "WIX header truncated: ${file.name}" }
            val titleBytes = ByteArray(TITLE_BYTES)
            raf.readFully(titleBytes)
            val title = titleBytes.takeWhile { it.toInt() != 0 }.toByteArray().toString(Charsets.ISO_8859_1)
            val count = readIntLE(raf)
            val versionFlag = readIntLE(raf)
            require(count in 0..MAX_ENTRIES) { "WIX invalid entry count=$count file=${file.name}" }
            raf.seek(headerBytes.toLong())
            val bytesNeeded = count.toLong() * 4L
            require(raf.filePointer + bytesNeeded <= raf.length()) {
                "WIX offset table truncated: ${file.name}, count=$count"
            }
            val offsets = IntArray(count) {
                val value = readIntLE(raf)
                require(value >= 0 && value.toLong() <= raf.length()) {
                    "WIX offset out of range at index=$it value=$value file=${file.name}"
                }
                value
            }
            return WixIndex(title, versionFlag, offsets)
        }
    }

    internal fun readIntLE(raf: RandomAccessFile): Int {
        val b0 = raf.read()
        val b1 = raf.read()
        val b2 = raf.read()
        val b3 = raf.read()
        require(b0 >= 0 && b1 >= 0 && b2 >= 0 && b3 >= 0) { "Unexpected EOF reading int32" }
        return b0 or (b1 shl 8) or (b2 shl 16) or (b3 shl 24)
    }

    internal fun readU16LE(raf: RandomAccessFile): Int {
        val lo = raf.read()
        val hi = raf.read()
        require(lo >= 0 && hi >= 0) { "Unexpected EOF reading uint16" }
        return lo or (hi shl 8)
    }
}
