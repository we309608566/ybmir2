package com.mir2.res

/**
 * Maps a MAP cell's layer and area byte to its official WIL library.
 * Area 0 uses Objects.wil; area N uses Objects(N+1).wil.
 */
object MapLibraryResolver {
    fun forLayer(layer: Int, area: Int): String = when (layer) {
        0 -> "Tiles"
        1 -> "SmTiles"
        2 -> objects(area)
        else -> throw IllegalArgumentException("Unknown map layer: $layer")
    }

    fun objects(area: Int): String {
        require(area in 0..255) { "Invalid map object area: $area" }
        return if (area == 0) "Objects" else "Objects${area + 1}"
    }


    /** Returns the zero-based WIL frame sequence, including the active door offset. */
    fun foregroundFrameIds(tile: SmTile): IntArray {
        val base = tile.foreground and 0x7fff
        if (base <= 0) return intArrayOf()
        val animationCount = (tile.animationFrame and 0x7f).coerceAtLeast(1)
        val doorOffset = if ((tile.doorOffset and 0x80) != 0 &&
            (tile.doorIndex and 0x7f) > 0) tile.doorOffset and 0x7f else 0
        return IntArray(animationCount) { frame -> base + doorOffset + frame - 1 }
    }

    /** Resolves the currently displayed frame using the same sequence used by preloading. */
    fun foregroundFrameId(tile: SmTile, animationClock: Long): Int {
        val base = tile.foreground and 0x7fff
        if (base <= 0) return -1
        val count = tile.animationFrame and 0x7f
        var image = base
        if (count > 0) {
            val delay = tile.animationTick.coerceAtLeast(1).toLong() + 1L
            val cycle = count.toLong() * delay
            image += ((animationClock % cycle) / delay).toInt()
        }
        if ((tile.doorOffset and 0x80) != 0 && (tile.doorIndex and 0x7f) > 0) {
            image += tile.doorOffset and 0x7f
        }
        return image - 1
    }
}
