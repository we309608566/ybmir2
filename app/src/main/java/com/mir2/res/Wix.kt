package com.mir2.res

import java.io.File
import java.io.RandomAccessFile

data class WixIndex(val offsets: IntArray) {
    val size: Int get() = offsets.size
    operator fun get(index: Int): Int = offsets[index]
}

object Wix {
    fun read(file: File, maxEntries: Int = 2_000_000): WixIndex {
        require(file.isFile) { "WIX missing: ${file.absolutePath}" }
        RandomAccessFile(file, "r").use { raf ->
            require(raf.length() >= 4) { "WIX header truncated: ${file.name}" }
            val count = readIntLE(raf)
            require(count in 0..maxEntries) { "WIX invalid entry count=$count file=${file.name}" }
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
            return WixIndex(offsets)
        }
    }

    internal fun readIntLE(raf: RandomAccessFile): Int {
        val b0 = raf.read()
        val b1 = raf.read()
        val b2 = raf.read()
        val b3 = raf.read()
        require(b3 >= 0) { "Unexpected EOF reading int32" }
        return b0 or (b1 shl 8) or (b2 shl 16) or (b3 shl 24)
    }

    internal fun readU16LE(raf: RandomAccessFile): Int {
        val lo = raf.read()
        val hi = raf.read()
        require(hi >= 0) { "Unexpected EOF reading uint16" }
        return lo or (hi shl 8)
    }
}
