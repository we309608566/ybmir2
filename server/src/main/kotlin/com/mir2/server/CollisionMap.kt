package com.mir2.server

import java.io.File
import java.io.RandomAccessFile

class CollisionMap private constructor(
    val width: Int,
    val height: Int,
    private val walkableCells: ByteArray
) {
    fun isWalkable(x: Int, y: Int): Boolean {
        if (x !in 0 until width || y !in 0 until height) return false
        return (walkableCells[y * width + x].toInt() and 0xff) != 0
    }

    companion object {
        private const val HEADER_BYTES = 52L
        private const val TILE_BYTES = 12L

        fun load(file: File): CollisionMap? {
            if (!file.isFile) {
                System.err.println("Collision map missing: ${file.absolutePath}; server will enforce bounds only")
                return null
            }
            RandomAccessFile(file, "r").use { raf ->
                require(raf.length() >= HEADER_BYTES) { "Map header truncated: ${file.name}" }
                val width = readU16LE(raf)
                val height = readU16LE(raf)
                require(width in 1..4096 && height in 1..4096) { "Invalid collision map dimensions: ${file.name}" }
                require(HEADER_BYTES + width.toLong() * height * TILE_BYTES <= raf.length()) {
                    "Collision map tile data truncated: ${file.name}"
                }
                val pass = ByteArray(width * height)
                // Original TMapInfo loading sets chFlag=1 for wBkImg $8000 and
                // chFlag=2 for wFrImg $8000. CanWalk rejects any nonzero chFlag.
                // DoorIndex/DoorOffset are visual/door metadata and are not terrain blockers here.
                // Source map records are column-major; runtime collision queries are row-major.
                for (x in 0 until width) {
                    for (y in 0 until height) {
                        val fileIndex = x * height + y
                        val recordOffset = HEADER_BYTES + fileIndex.toLong() * TILE_BYTES
                        raf.seek(recordOffset)
                        val background = readU16LE(raf)
                        raf.seek(recordOffset + 4L)
                        val foreground = readU16LE(raf)
                        val blocked = (background and 0x8000) != 0 || (foreground and 0x8000) != 0
                        pass[y * width + x] = if (blocked) 0 else 1
                    }
                }
                println("Loaded collision map ${file.name} dimensions=${width}x$height")
                return CollisionMap(width, height, pass)
            }
        }

        private fun readU16LE(raf: RandomAccessFile): Int {
            val lo = raf.read()
            val hi = raf.read()
            require(lo >= 0 && hi >= 0) { "Unexpected EOF reading map dimensions" }
            return lo or (hi shl 8)
        }
    }
}
