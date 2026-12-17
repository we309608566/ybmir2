package com.mir2.scene

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import com.mir2.res.MapData
import com.mir2.res.SmTile
import kotlin.math.ceil

/**
 * Isometric Mir2 tile renderer in the 960x540 logical coordinate space.
 * Tile coordinates are transformed as (x-y)*24, (x+y)*16 for 48x32 cells.
 */
class MapSceneRenderer(
    val map: MapData,
    private val tileWidth: Float = 48f,
    private val tileHeight: Float = 32f,
    private val backdrop: Bitmap? = null,
    private val frameOffset: (layer: Int, frameId: Int) -> Pair<Int, Int>? = { _, _ -> null },
    private val frameFor: (layer: Int, frameId: Int) -> Bitmap?
) {
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val halfW get() = tileWidth / 2f
    private val halfH get() = tileHeight / 2f

    fun draw(canvas: Canvas, cameraX: Float, cameraY: Float) {
        canvas.drawColor(android.graphics.Color.BLACK)
        backdrop?.let { canvas.drawBitmap(it, null, RectF(0f, 0f, LOGICAL_WIDTH, LOGICAL_HEIGHT), paint) }

        val camX = cameraX.coerceIn(0f, (map.width - 1).coerceAtLeast(0).toFloat())
        val camY = cameraY.coerceIn(0f, (map.height - 1).coerceAtLeast(0).toFloat())
        // A conservative diamond viewport bound; cells outside the canvas are culled below.
        val radius = ceil((LOGICAL_WIDTH / tileWidth + LOGICAL_HEIGHT / tileHeight) / 2f).toInt() + 2
        val startX = (camX.toInt() - radius).coerceAtLeast(0)
        val endX = (camX.toInt() + radius).coerceAtMost(map.width - 1)
        val startY = (camY.toInt() - radius).coerceAtLeast(0)
        val endY = (camY.toInt() + radius).coerceAtMost(map.height - 1)
        val centerX = LOGICAL_WIDTH / 2f
        val centerY = LOGICAL_HEIGHT / 2f

        // Ground, wall and decor passes each follow the isometric painter order (x+y).
        for (layer in 0..2) {
            val minDiagonal = startX + startY
            val maxDiagonal = endX + endY
            for (diagonal in minDiagonal..maxDiagonal) {
                val firstX = maxOf(startX, diagonal - endY)
                val lastX = minOf(endX, diagonal - startY)
                for (x in firstX..lastX) {
                    val y = diagonal - x
                    val tile = map.tile(x, y) ?: continue
                    val id = layerId(tile, layer)
                    if (id == 0) continue
                    val screenCenterX = centerX + ((x - camX) - (y - camY)) * halfW
                    val screenCenterY = centerY + ((x - camX) + (y - camY)) * halfH
                    if (screenCenterX < -tileWidth || screenCenterX > LOGICAL_WIDTH + tileWidth ||
                        screenCenterY < -tileHeight || screenCenterY > LOGICAL_HEIGHT + tileHeight) continue
                    val bitmap = frameFor(layer, id) ?: continue
                    val offset = frameOffset(layer, id) ?: (0 to 0)
                    canvas.drawBitmap(
                        bitmap,
                        screenCenterX - bitmap.width / 2f + offset.first,
                        screenCenterY - bitmap.height / 2f + offset.second,
                        paint
                    )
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
