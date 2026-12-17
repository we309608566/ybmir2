package com.mir2.scene

import android.graphics.Canvas
import com.mir2.res.MapData

class TileLayer(var map: MapData? = null) {
    fun draw(canvas: Canvas, drawTile: (Canvas, Int, Int, Int) -> Unit) {
        val data = map ?: return
        for (y in 0 until data.height) for (x in 0 until data.width) {
            val tile = data.tile(x, y) ?: continue
            if (tile.background != 0) drawTile(canvas, x, y, tile.background)
            if (tile.middle != 0) drawTile(canvas, x, y, tile.middle)
            if (tile.foreground != 0) drawTile(canvas, x, y, tile.foreground)
        }
    }
}
