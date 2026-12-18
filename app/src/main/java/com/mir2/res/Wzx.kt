package com.mir2.res

import java.io.File
import java.io.RandomAccessFile

data class WzxIndex(val title: String, val versionFlag: Int, val offsets: IntArray) {
    val size: Int get() = offsets.size
    operator fun get(index: Int): Int = offsets[index]
}

/** Shanda WZL companion WZX index: 40-byte title, format/version flag, count, then int32 LE offsets. */
object Wzx {
    const val HEADER_BYTES = 48
    private const val TITLE_BYTES = 40
    private const val MAX_ENTRIES = 2_000_000

    fun read(file: File): WzxIndex {
        require(file.isFile) { "WZX missing: ${file.absolutePath}" }
        RandomAccessFile(file, "r").use { raf ->
            require(raf.length() >= HEADER_BYTES) { "WZX header truncated: ${file.name}" }
            val titleBytes = ByteArray(TITLE_BYTES)
            raf.readFully(titleBytes)
            val title = titleBytes.takeWhile { it.toInt() != 0 }.toByteArray().toString(Charsets.ISO_8859_1)
            val version = readIntLE(raf)
            val count = readIntLE(raf)
            require(count in 0..MAX_ENTRIES) { "WZX invalid index count=$count file=${file.name}" }
            require(HEADER_BYTES.toLong() + count.toLong() * 4L <= raf.length()) {
                "WZX offset table truncated file=${file.name} count=$count"
            }
            val offsets = IntArray(count) {
                val offset = readIntLE(raf)
                require(offset >= 0) { "WZX negative frame offset index=$it offset=$offset file=${file.name}" }
                offset
            }
            return WzxIndex(title, version, offsets)
        }
    }

    private fun readIntLE(raf: RandomAccessFile): Int {
        val b0 = raf.read()
        val b1 = raf.read()
        val b2 = raf.read()
        val b3 = raf.read()
        require(b0 >= 0 && b1 >= 0 && b2 >= 0 && b3 >= 0) { "Unexpected EOF in WZX" }
        return b0 or (b1 shl 8) or (b2 shl 16) or (b3 shl 24)
    }
}
