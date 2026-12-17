package com.mir2.scene

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import com.mir2.res.MapData
import com.mir2.res.SmTile

class MapSceneRenderer(
    val map: MapData,
    private val tileWidth: Float = 48f,
    private val tileHeight: Float = 32f,
    private val backdrop: Bitmap? = null,
    private val frameFor: (layer: Int, frameId: Int) -> Bitmap?
) {
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)

    fun draw(canvas: Canvas, cameraX: Float, cameraY: Float) {
        canvas.drawColor(android.graphics.Color.BLACK)
        backdrop?.let { canvas.drawBitmap(it, null, RectF(0f, 0f, LOGICAL_WIDTH, LOGICAL_HEIGHT), paint) }
        val centerX = LOGICAL_WIDTH / 2f
        val centerY = LOGICAL_HEIGHT / 2f
        val columns = (LOGICAL_WIDTH / tileWidth).toInt() + 4
        val rows = (LOGICAL_HEIGHT / tileHeight).toInt() + 4
        val halfColumns = columns / 2f
        val halfRows = rows / 2f
        val cameraTileX = if (map.width > columns) cameraX.coerceIn(halfColumns, map.width - halfColumns) else map.width / 2f
        val cameraTileY = if (map.height > rows) cameraY.coerceIn(halfRows, map.height - halfRows) else map.height / 2f
        val startX = (cameraTileX - halfColumns).toInt().coerceAtLeast(0)
        val startY = (cameraTileY - halfRows).toInt().coerceAtLeast(0)
        val endX = (startX + columns).coerceAtMost(map.width)
        val endY = (startY + rows).coerceAtMost(map.height)

        // Back-to-front tile passes; object y-sorting is performed by ObjectLayer.
        for (layer in 0..2) {
            for (y in startY until endY) {
                for (x in startX until endX) {
                    val tile = map.tile(x, y) ?: continue
                    val id = layerId(tile, layer)
                    if (id == 0) continue
                    val bitmap = frameFor(layer, id) ?: continue
                    val screenX = centerX + (x - cameraTileX) * tileWidth
                    val screenY = centerY + (y - cameraTileY) * tileHeight
                    canvas.drawBitmap(bitmap, screenX, screenY, paint)
                }
            }
        }
    }

    private fun layerId(tile: SmTile, layer: Int): Int = when (layer) {
        0 -> tile.background
        1 -> tile.middle
        else -> tile.foreground
    }

    companion object {
        private const val LOGICAL_WIDTH = 960f
        private const val LOGICAL_HEIGHT = 540f
    }
}
