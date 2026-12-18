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
                // TMapInfo has doorIndex at byte 6 and doorOffset at byte 7.
                // The high bit marks a door; the high bit in doorOffset means it is open.
                // Source map records are column-major; runtime collision queries are row-major.
                for (x in 0 until width) {
                    for (y in 0 until height) {
                        val fileIndex = x * height + y
                        val recordOffset = HEADER_BYTES + fileIndex.toLong() * TILE_BYTES
                        raf.seek(recordOffset)
                        val background = readU16LE(raf)
                        raf.seek(recordOffset + 4L)
                        val foreground = readU16LE(raf)
                        raf.seek(recordOffset + 6L)
                        val doorIndex = raf.read()
                        val doorOffset = raf.read()
                        require(doorIndex >= 0 && doorOffset >= 0) {
                            "Collision map EOF at cell=($x,$y) file=${file.name}"
                        }
                        val blockedByImage = (background and 0x8000) != 0 || (foreground and 0x8000) != 0
                        val blockedByClosedDoor = (doorIndex and 0x80) != 0 && (doorOffset and 0x80) == 0
                        val blocked = blockedByImage || blockedByClosedDoor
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
