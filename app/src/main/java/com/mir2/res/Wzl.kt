package com.mir2.res

import java.io.File
import java.io.RandomAccessFile

data class WzlEntry(val index: Int, val nextOffset: Int, val typeFlags: Int, val dataOffset: Int)

data class WzlLibrary(
    val file: File,
    val versionTag: ByteArray,
    val entries: List<WzlEntry>
)

/**
 * Reads the v4-described WZL directory envelope without decoding image payloads.
 * All offsets are validated against the physical file before being exposed.
 */
object Wzl {
    private const val DIRECTORY_ENTRY_BYTES = 12
    private const val MAX_ENTRIES = 2_000_000

    fun open(file: File): WzlLibrary {
        require(file.isFile) { "WZL missing: ${file.absolutePath}" }
        RandomAccessFile(file, "r").use { raf ->
            require(raf.length() >= 8) { "WZL header truncated: ${file.name}" }
            val tag = ByteArray(4).also { raf.readFully(it) }
            val count = Wix.readIntLE(raf)
            require(count in 0..MAX_ENTRIES) { "WZL invalid count=$count file=${file.name}" }
            val tableEnd = raf.filePointer + count.toLong() * 4L
            require(tableEnd <= raf.length()) { "WZL index table truncated: ${file.name}" }
            val starts = IntArray(count) { Wix.readIntLE(raf) }
            val result = ArrayList<WzlEntry>(count)
            starts.forEachIndexed { index, offset ->
                require(offset >= 0 && offset.toLong() + DIRECTORY_ENTRY_BYTES <= raf.length()) {
                    "WZL directory offset invalid index=$index offset=$offset file=${file.name}"
                }
                raf.seek(offset.toLong())
                val next = Wix.readIntLE(raf)
                val flags = Wix.readIntLE(raf)
                val data = Wix.readIntLE(raf)
                if (next != 0) require(next >= 0 && next.toLong() < raf.length()) {
                    "WZL next pointer invalid index=$index next=$next file=${file.name}"
                }
                if (data != 0) require(data >= 0 && data.toLong() < raf.length()) {
                    "WZL data pointer invalid index=$index data=$data file=${file.name}"
                }
                result += WzlEntry(index, next, flags, data)
            }
            if (count > 0) {
                val byOffset = starts.indices.associateBy { starts[it] }
                val visited = BooleanArray(count)
                var cursor = starts[0]
                var traversed = 0
                while (cursor != 0) {
                    val index = byOffset[cursor]
                        ?: throw IllegalArgumentException("WZL next pointer not in index table offset=$cursor file=${file.name}")
                    require(!visited[index]) { "WZL directory chain cycle at index=$index file=${file.name}" }
                    visited[index] = true
                    traversed++
                    cursor = result[index].nextOffset
                    require(traversed <= count) { "WZL directory chain overflow file=${file.name}" }
                }
                require(traversed == count) {
                    "WZL directory chain incomplete traversed=$traversed count=$count file=${file.name}"
                }
            }
            return WzlLibrary(file, tag, result)
        }
    }
}
