package com.mir2.res

import java.io.File
import java.io.RandomAccessFile

data class SmTile(
    val background: Int,
    val middle: Int,
    val foreground: Int,
    val doorIndex: Int,
    val doorOffset: Int,
    val animationFrame: Int,
    val animationTick: Int,
    val area: Int,
    val light: Int
)

data class MapPosition(val x: Float, val y: Float)

data class MapData(val width: Int, val height: Int, val tiles: Array<SmTile>, val cellBytes: Int = 12) {
    init {
        require(width > 0 && height > 0) { "Map dimensions must be positive: ${width}x$height" }
        require(width.toLong() * height.toLong() == tiles.size.toLong()) {
            "Map tile count mismatch: dimensions=${width}x$height tiles=${tiles.size}"
        }
        require(cellBytes in 12..64) { "Unsupported map cell size: $cellBytes" }
    }

    fun tile(x: Int, y: Int): SmTile? =
        if (x in 0 until width && y in 0 until height) tiles[y * width + x] else null

    /** Terrain collision only; door state is evaluated separately. */
    /**
     * Delphi TMap.CanMove checks the background collision bit (wBkImg bit 15).
     * The foreground bit belongs to CanFly and must not block ordinary walking.
     */
    fun isWalkable(x: Int, y: Int): Boolean = tile(x, y)?.let { cell ->
        (cell.background and 0x8000) == 0
    } ?: false

    /** Client TMap.CanMove blocks the door cell unless its open bit is set. */
    fun isDoorPassable(x: Int, y: Int): Boolean = tile(x, y)?.let { cell ->
        (cell.doorIndex and 0x80) == 0 || (cell.doorOffset and 0x80) != 0
    } ?: false

    fun isPassable(x: Int, y: Int): Boolean = isWalkable(x, y) && isDoorPassable(x, y)

    /** Finds a nearby passable spawn without placing the player inside a wall or closed door. */
    fun nearestPassable(x: Int, y: Int, maxRadius: Int = 12): MapPosition? {
        require(maxRadius >= 0)
        if (x !in 0 until width || y !in 0 until height) return null
        val originX = x
        val originY = y
        if (isPassable(originX, originY)) return MapPosition(originX.toFloat(), originY.toFloat())
        for (radius in 1..maxRadius) {
            for (dx in -radius..radius) {
                val dy = radius - kotlin.math.abs(dx)
                val candidateX = originX + dx
                val candidateY1 = originY - dy
                if (isPassable(candidateX, candidateY1)) return MapPosition(candidateX.toFloat(), candidateY1.toFloat())
                if (dy != 0) {
                    val candidateY2 = originY + dy
                    if (isPassable(candidateX, candidateY2)) return MapPosition(candidateX.toFloat(), candidateY2.toFloat())
                }
            }
        }
        return null
    }

    /**
     * Move in continuous tile coordinates while respecting cell collision.
     * If a diagonal step is blocked, resolve each axis independently so the
     * player can slide along a wall instead of stopping completely.
     */
    fun resolveMovement(fromX: Float, fromY: Float, toX: Float, toY: Float): MapPosition {
        val maxX = (width - 1).coerceAtLeast(0).toFloat()
        val maxY = (height - 1).coerceAtLeast(0).toFloat()
        // Float.coerceIn does not sanitize NaN: it can propagate through the
        // collision resolver and poison the player's world/camera coordinates.
        // Reject malformed movement atomically and preserve the last valid point.
        if (!fromX.isFinite() || !fromY.isFinite() ||
            !toX.isFinite() || !toY.isFinite()) {
            val safeX = if (fromX.isFinite()) fromX.coerceIn(0f, maxX) else 0f
            val safeY = if (fromY.isFinite()) fromY.coerceIn(0f, maxY) else 0f
            return MapPosition(safeX, safeY)
        }
        val startX = fromX.coerceIn(0f, maxX)
        val startY = fromY.coerceIn(0f, maxY)
        val targetX = toX.coerceIn(0f, maxX)
        val targetY = toY.coerceIn(0f, maxY)
        if (canTraverse(startX.toInt(), startY.toInt(), targetX.toInt(), targetY.toInt())) {
            return MapPosition(targetX, targetY)
        }

        var resolvedX = startX
        var resolvedY = startY
        if (canTraverse(startX.toInt(), startY.toInt(), targetX.toInt(), startY.toInt())) {
            resolvedX = targetX
        }
        if (canTraverse(resolvedX.toInt(), startY.toInt(), resolvedX.toInt(), targetY.toInt())) {
            resolvedY = targetY
        }
        return MapPosition(resolvedX, resolvedY)
    }

    fun canTraverse(fromX: Int, fromY: Int, toX: Int, toY: Int): Boolean {
        if (tile(fromX, fromY) == null || tile(toX, toY) == null) return false
        if (fromX == toX && fromY == toY) return isPassable(fromX, fromY)
        if (!isPassable(toX, toY)) return false
        var x = fromX
        var y = fromY
        val dx = kotlin.math.abs(toX - fromX)
        val dy = kotlin.math.abs(toY - fromY)
        val stepX = if (fromX < toX) 1 else -1
        val stepY = if (fromY < toY) 1 else -1
        var error = dx - dy
        while (x != toX || y != toY) {
            val oldX = x
            val oldY = y
            val doubledError = error * 2
            if (doubledError > -dy) {
                error -= dy
                x += stepX
            }
            if (doubledError < dx) {
                error += dx
                y += stepY
            }
            if (x != oldX && y != oldY &&
                (!isPassable(x, oldY) || !isPassable(oldX, y))) return false
            if (!isPassable(x, y)) return false
        }
        return true
    }
}

object MapReader {
    private const val MIN_TILE_BYTES = 12

    /**
     * headerBytes and map dimensions are supplied by the verified MapInfo/original header reader.
     * The tile parser itself always advances by exactly twelve bytes.
     */
    fun readTiles(file: File, width: Int, height: Int, headerBytes: Long): MapData {
        require(file.isFile) { "Map file missing: ${file.absolutePath}" }
        require(width > 0 && height > 0 && width.toLong() * height <= 4_000_000L) {
            "Invalid map dimensions ${width}x$height file=${file.name}"
        }
        val count = width * height
        RandomAccessFile(file, "r").use { raf ->
            require(headerBytes >= 0 && headerBytes <= raf.length()) {
                "Invalid map header offset file=${file.name} header=$headerBytes"
            }
            val payloadBytes = raf.length() - headerBytes
            require(payloadBytes % count.toLong() == 0L) {
                "Map payload is not evenly divisible by cell count file=${file.name} bytes=$payloadBytes cells=$count"
            }
            val cellBytes = (payloadBytes / count).toInt()
            require(cellBytes in MIN_TILE_BYTES..64) {
                "Unsupported MAP cell size=$cellBytes file=${file.name}; expected at least $MIN_TILE_BYTES bytes"
            }
            val requiredEnd = headerBytes + count.toLong() * cellBytes
            require(requiredEnd == raf.length()) {
                "Map tile data truncated file=${file.name} header=$headerBytes dimensions=${width}x$height"
            }
            raf.seek(headerBytes)
            val tiles = Array(count) { SmTile(0, 0, 0, 0, 0, 0, 0, 0, 0) }
            // The original map stream is column-major: all Y cells for X=0, then X=1, etc.
            for (x in 0 until width) {
                for (y in 0 until height) {
                    val background = Wix.readU16LE(raf)
                    val middle = Wix.readU16LE(raf)
                    val foreground = Wix.readU16LE(raf)
                    val doorIndex = raf.read()
                    val doorOffset = raf.read()
                    val animationFrame = raf.read()
                    val animationTick = raf.read()
                    val area = raf.read()
                    val light = raf.read()
                    require(doorIndex >= 0 && doorOffset >= 0 && animationFrame >= 0 &&
                        animationTick >= 0 && area >= 0 && light >= 0) {
                        "Unexpected EOF in TMapInfo file=${file.name} cell=($x,$y)"
                    }
                    tiles[y * width + x] = SmTile(
                        background, middle, foreground, doorIndex, doorOffset,
                        animationFrame, animationTick, area, light
                    )
                    if (cellBytes > MIN_TILE_BYTES) raf.seek(raf.filePointer + cellBytes - MIN_TILE_BYTES)
                }
            }
            return MapData(width, height, tiles, cellBytes)
        }
    }

    fun readMap(file: File): MapData {
        val header = MapHeaderReader.read(file)
        return readTiles(file, header.width, header.height, MapHeaderReader.HEADER_BYTES.toLong())
    }

}
