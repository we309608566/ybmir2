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
        require(area in 0..254) { "Invalid map object area: $area" }
        return if (area == 0) "Objects" else "Objects${area + 1}"
    }
}
