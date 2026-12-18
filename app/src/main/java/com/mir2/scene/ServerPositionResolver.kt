package com.mir2.scene

import com.mir2.res.MapData
import com.mir2.res.MapPosition

/**
 * Server movement acknowledgements must refer to an exact passable cell.
 * Unlike spawn recovery, acknowledgements are never shifted to a nearby tile.
 */
internal fun authoritativeServerPosition(map: MapData?, x: Int, y: Int): MapPosition? {
    if (map == null) {
        return if (x in 0..255 && y in 0..255) MapPosition(x.toFloat(), y.toFloat()) else null
    }
    return if (map.isPassable(x, y)) MapPosition(x.toFloat(), y.toFloat()) else null
}
