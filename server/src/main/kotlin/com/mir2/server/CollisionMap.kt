package com.mir2.server

import java.io.File
import java.io.RandomAccessFile

class CollisionMap private constructor(
    val width: Int,
    val height: Int,
    private val terrainWalkable: ByteArray,
    private val closedDoorCells: ByteArray
) {
    /** Original TEnvirnoment.CanWalk terrain flag check. */
    fun isWalkable(x: Int, y: Int): Boolean {
        if (x !in 0 until width || y !in 0 until height) return false
        return terrainWalkable[y * width + x].toInt() != 0
    }

    /** Original client TMap.CanMove: only a closed door on this exact cell blocks it. */
    fun isDoorPassable(x: Int, y: Int): Boolean {
        if (x !in 0 until width || y !in 0 until height) return false
        return closedDoorCells[y * width + x].toInt() == 0
    }

    fun isPassable(x: Int, y: Int): Boolean = isWalkable(x, y) && isDoorPassable(x, y)

    /** Original TEnvirnoment.ArroundDoorOpened: gate transitions require the surrounding 3x3 to be clear. */
    fun isDoorAreaOpen(x: Int, y: Int): Boolean {
        if (x !in 0 until width || y !in 0 until height) return false
        for (doorY in (y - 1).coerceAtLeast(0)..(y + 1).coerceAtMost(height - 1)) {
            for (doorX in (x - 1).coerceAtLeast(0)..(x + 1).coerceAtMost(width - 1)) {
                if (closedDoorCells[doorY * width + doorX].toInt() != 0) return false
            }
        }
        return true
    }

    /** Server TEnvirnoment.ArroundDoorOpened: closed doors exclude their surrounding 3x3 area. */
    fun isDoorAreaOpen(x: Int, y: Int): Boolean {
        if (x !in 0 until width || y !in 0 until height) return false
        for (doorY in (y - 1).coerceAtLeast(0)..(y + 1).coerceAtMost(height - 1)) {
            for (doorX in (x - 1).coerceAtLeast(0)..(x + 1).coerceAtMost(width - 1)) {
                if (!isDoorPassable(doorX, doorY)) return false
            }
        }
        return true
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
                val terrain = ByteArray(width * height)
                val closedDoors = ByteArray(width * height)
                // Source records are column-major; runtime arrays are row-major.
                // Read sequentially to avoid a seek per cell on large maps.
                // chFlag is set by the background/foreground high bits; door proximity is separate.
                raf.seek(HEADER_BYTES)
                for (x in 0 until width) {
                    for (y in 0 until height) {
                        val background = readU16LE(raf)
                        readU16LE(raf) // middle image
                        val foreground = readU16LE(raf)
                        val doorIndex = raf.read()
                        val doorOffset = raf.read()
                        raf.readFully(ByteArray(4))
                        require(doorIndex >= 0 && doorOffset >= 0) {
                            "Collision metadata EOF at cell=($x,$y) file=${file.name}"
                        }
                        val terrainBlocked = (background and 0x8000) != 0 || (foreground and 0x8000) != 0
                        val closedDoor = (doorIndex and 0x80) != 0 && (doorOffset and 0x80) == 0
                        val index = y * width + x
                        terrain[index] = if (terrainBlocked) 0 else 1
                        closedDoors[index] = if (closedDoor) 1 else 0
                    }
                }
                println("Loaded collision map ${file.name} dimensions=${width}x$height")
                return CollisionMap(width, height, terrain, closedDoors)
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
