package com.mir2.scene

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import com.mir2.res.MapData
import com.mir2.res.SmTile
import kotlin.math.ceil

/**
 * Renders the original Mir2 48x32 map-cell grid in logical screen coordinates.
 * The artwork is diamond/isometric, but map cells are addressed on the original
 * orthogonal X/Y grid; applying an extra isometric transform would skew the map.
 */
class MapSceneRenderer(
    val map: MapData,
    private val tileWidth: Float = 48f,
    private val tileHeight: Float = 32f,
    private val backdrop: Bitmap? = null,
    private val frameOffset: (layer: Int, frameId: Int, area: Int) -> Pair<Int, Int>? = { _, _, _ -> null },
    private val frameFor: (layer: Int, frameId: Int, area: Int) -> Bitmap?
) {
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)

    fun draw(canvas: Canvas, cameraX: Float, cameraY: Float) {
        canvas.drawColor(android.graphics.Color.BLACK)
        backdrop?.let { canvas.drawBitmap(it, null, RectF(0f, 0f, LOGICAL_WIDTH, LOGICAL_HEIGHT), paint) }

        val camX = cameraX.coerceIn(0f, (map.width - 1).coerceAtLeast(0).toFloat())
        val camY = cameraY.coerceIn(0f, (map.height - 1).coerceAtLeast(0).toFloat())
        val radiusX = ceil(LOGICAL_WIDTH / tileWidth / 2f).toInt() + 2
        val radiusY = ceil(LOGICAL_HEIGHT / tileHeight / 2f).toInt() + 2
        val startX = (camX.toInt() - radiusX).coerceAtLeast(0)
        val endX = (camX.toInt() + radiusX).coerceAtMost(map.width - 1)
        val startY = (camY.toInt() - radiusY).coerceAtLeast(0)
        val endY = (camY.toInt() + radiusY).coerceAtMost(map.height - 1)
        val centerX = LOGICAL_WIDTH / 2f
        val centerY = LOGICAL_HEIGHT / 2f

        // Preserve the original back / middle / front passes and Y-then-X painter order.
        for (layer in 0..2) {
            for (y in startY..endY) {
                for (x in startX..endX) {
                    if (layer == 0 && (x % 2 != 0 || y % 2 != 0)) continue
                    val tile = map.tile(x, y) ?: continue
                    val id = layerId(tile, layer)
                    if (id < 0) continue
                    val screenX = centerX + (x - camX) * tileWidth
                    val screenY = centerY + (y - camY) * tileHeight
                    if (screenX < -tileWidth || screenX > LOGICAL_WIDTH + tileWidth ||
                        screenY < -tileHeight || screenY > LOGICAL_HEIGHT + tileHeight) continue
                    val bitmap = frameFor(layer, id, tile.area) ?: continue
                    val offset = frameOffset(layer, id, tile.area) ?: (0 to 0)
                    canvas.drawBitmap(bitmap, screenX + offset.first, screenY + offset.second, paint)
                }
            }
        }
    }

    private fun layerId(tile: SmTile, layer: Int): Int = when (layer) {
        0 -> (tile.background and 0x7fff) - 1
        1 -> tile.middle - 1
        else -> (tile.foreground and 0x7fff) - 1
    }

    companion object {
        private const val LOGICAL_WIDTH = 960f
        private const val LOGICAL_HEIGHT = 540f
    }
}
