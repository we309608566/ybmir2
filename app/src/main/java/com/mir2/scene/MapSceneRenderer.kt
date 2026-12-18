package com.mir2.scene

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import com.mir2.res.MapData
import com.mir2.res.SmTile
import com.mir2.res.MapLibraryResolver
import kotlin.math.ceil
import java.util.concurrent.atomic.AtomicLong

/** WIL HotX/HotY define the sprite origin relative to the actor's map position. */
internal fun playerSpriteOrigin(
    screenX: Float,
    screenY: Float,
    hotX: Int,
    hotY: Int
): Pair<Float, Float> = (screenX + hotX) to (screenY + hotY)

internal data class MapScanBounds(val startX: Int, val endX: Int, val startY: Int, val endY: Int)

/** Pure camera and scan geometry shared by renderer, preloader, and local JVM tests. */
internal object MapRenderGeometry {
    private const val LOGICAL_WIDTH = 960f
    private const val LOGICAL_HEIGHT = 540f
    private const val TILE_WIDTH = 48f
    private const val TILE_HEIGHT = 32f

    fun foregroundScanBounds(
        mapWidth: Int,
        mapHeight: Int,
        cameraX: Float,
        cameraY: Float,
        radiusX: Int = ceil(LOGICAL_WIDTH / TILE_WIDTH / 2f).toInt() + 2,
        radiusY: Int = ceil(LOGICAL_HEIGHT / TILE_HEIGHT / 2f).toInt() + 2
    ): MapScanBounds = MapScanBounds(
        startX = (cameraX.toInt() - radiusX - 4).coerceAtLeast(0),
        endX = (cameraX.toInt() + radiusX + 4).coerceAtMost(mapWidth - 1),
        startY = (cameraY.toInt() - radiusY - 10).coerceAtLeast(0),
        endY = (cameraY.toInt() + radiusY).coerceAtMost(mapHeight - 1)
    )

    /** Match the renderer's outward alignment for 2x2 background tiles. */
    fun backgroundScanBounds(mapWidth: Int, mapHeight: Int, foreground: MapScanBounds): MapScanBounds =
        MapScanBounds(
            startX = if (foreground.startX % 2 == 1) (foreground.startX - 1).coerceAtLeast(0) else foreground.startX,
            endX = if (foreground.endX % 2 == 1) (foreground.endX + 1).coerceAtMost(mapWidth - 1) else foreground.endX,
            startY = if (foreground.startY % 2 == 1) (foreground.startY - 1).coerceAtLeast(0) else foreground.startY,
            endY = if (foreground.endY % 2 == 1) (foreground.endY + 1).coerceAtMost(mapHeight - 1) else foreground.endY
        )

    fun cameraCenter(
        mapWidth: Int,
        mapHeight: Int,
        playerX: Float,
        playerY: Float,
        tileWidth: Float = TILE_WIDTH,
        tileHeight: Float = TILE_HEIGHT
    ): Pair<Float, Float> {
        require(tileWidth > 0f && tileHeight > 0f)
        val viewTilesX = LOGICAL_WIDTH / tileWidth
        val viewTilesY = LOGICAL_HEIGHT / tileHeight
        val camX = if (mapWidth <= viewTilesX) (mapWidth - 1) / 2f
            else playerX.coerceIn(viewTilesX / 2f, mapWidth - viewTilesX / 2f)
        val camY = if (mapHeight <= viewTilesY) (mapHeight - 1) / 2f
            else playerY.coerceIn(viewTilesY / 2f, mapHeight - viewTilesY / 2f)
        return camX to camY
    }
}

/**
 * Renders the original 48x32 MAP cell grid. Ground and middle passes are drawn first;
 * foreground objects and the player are then merged into one Y-sorted painter pass.
 */
class MapSceneRenderer(
    val map: MapData,
    private val tileWidth: Float = 48f,
    private val tileHeight: Float = 32f,
    private val backdrop: Bitmap? = null,
    private val frameOffset: (layer: Int, frameId: Int, area: Int) -> Pair<Int, Int>? = { _, _, _ -> null },
    private val frameFor: (layer: Int, frameId: Int, area: Int) -> Bitmap?
) {
    data class PlayerSprite(
        val x: Float,
        val y: Float,
        val bitmap: Bitmap?,
        val offsetX: Int = 0,
        val offsetY: Int = 0
    )

    private data class DrawCommand(
        val sortY: Float,
        val sortX: Float,
        val stableOrder: Int,
        val bitmap: Bitmap?,
        val drawX: Float,
        val drawY: Float,
        val alpha: Int,
        val additiveBlend: Boolean = false
    )

    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val animationCounter = AtomicLong(0L)

    /** Advance map animation once per game-loop update, never once per render pass. */
    fun advanceAnimation() {
        animationCounter.updateAndGet(::nextMapAnimationFrame)
    }

    fun draw(canvas: Canvas, cameraX: Float, cameraY: Float, player: PlayerSprite? = null) {
        canvas.drawColor(android.graphics.Color.BLACK)
        backdrop?.let { canvas.drawBitmap(it, null, RectF(0f, 0f, LOGICAL_WIDTH, LOGICAL_HEIGHT), paint) }

        val (camX, camY) = MapRenderGeometry.cameraCenter(
            map.width, map.height, cameraX, cameraY, tileWidth, tileHeight
        )
        val viewTilesX = LOGICAL_WIDTH / tileWidth
        val viewTilesY = LOGICAL_HEIGHT / tileHeight
        val radiusX = ceil(LOGICAL_WIDTH / tileWidth / 2f).toInt() + 2
        val radiusY = ceil(LOGICAL_HEIGHT / tileHeight / 2f).toInt() + 2
        val startX = (camX.toInt() - radiusX).coerceAtLeast(0)
        val endX = (camX.toInt() + radiusX).coerceAtMost(map.width - 1)
        val startY = (camY.toInt() - radiusY).coerceAtLeast(0)
        val endY = (camY.toInt() + radiusY).coerceAtMost(map.height - 1)
        val centerX = LOGICAL_WIDTH / 2f
        val centerY = LOGICAL_HEIGHT / 2f
        val animationFrame = animationCounter.get()

        // Background tiles are anchored on even/even cells; align the cull bounds
        // outward so an odd camera edge never drops the first visible 2x2 tile.
        val backStartX = if (startX % 2 == 1) (startX - 1).coerceAtLeast(0) else startX
        val backStartY = if (startY % 2 == 1) (startY - 1).coerceAtLeast(0) else startY
        val backEndX = if (endX % 2 == 1) (endX + 1).coerceAtMost(map.width - 1) else endX
        val backEndY = if (endY % 2 == 1) (endY + 1).coerceAtMost(map.height - 1) else endY
        for (y in backStartY..backEndY step 2) for (x in backStartX..backEndX step 2) {
            val tile = map.tile(x, y) ?: continue
            val id = layerId(tile, 0, animationFrame)
            if (id < 0) continue
            val screenX = centerX + (x - camX) * tileWidth
            val screenY = centerY + (y - camY) * tileHeight
            if (!visible(screenX, screenY)) continue
            val bitmap = frameFor(0, id, tile.area) ?: continue
            paint.alpha = 255
            canvas.drawBitmap(bitmap, screenX, screenY, paint)
        }

        // Original middle pass.
        for (y in startY..endY) for (x in startX..endX) {
            val tile = map.tile(x, y) ?: continue
            val id = layerId(tile, 1, animationFrame)
            if (id < 0) continue
            val screenX = centerX + (x - camX) * tileWidth
            val screenY = centerY + (y - camY) * tileHeight
            if (!visible(screenX, screenY)) continue
            val bitmap = frameFor(1, id, tile.area) ?: continue
            paint.alpha = 255
            canvas.drawBitmap(bitmap, screenX, screenY, paint)
        }

        // Foreground map objects are merged with the player and sorted by foot Y.
        val commands = ArrayList<DrawCommand>()
        var stableOrder = 0
        // Tall trees/buildings can extend into view from cells below or beside the viewport.
        val objectBounds = MapRenderGeometry.foregroundScanBounds(map.width, map.height, camX, camY, radiusX, radiusY)
        val objectStartX = objectBounds.startX
        val objectEndX = objectBounds.endX
        val objectStartY = objectBounds.startY
        val objectEndY = objectBounds.endY
        for (y in objectStartY..objectEndY) for (x in objectStartX..objectEndX) {
            val tile = map.tile(x, y) ?: continue
            val id = layerId(tile, 2, animationFrame)
            if (id < 0) continue
            val screenX = centerX + (x - camX) * tileWidth
            val screenY = centerY + (y - camY) * tileHeight
            val bitmap = frameFor(2, id, tile.area) ?: continue
            val offset = frameOffset(2, id, tile.area) ?: (0 to 0)
            val isBlend = (tile.animationFrame and 0x80) != 0
            val drawX = if (isBlend) screenX + offset.first - 2f else screenX
            val drawY = if (isBlend) screenY + offset.second - 68f
                else screenY + tileHeight - bitmap.height
            if (drawX + bitmap.width < 0f || drawX > LOGICAL_WIDTH ||
                drawY + bitmap.height < 0f || drawY > LOGICAL_HEIGHT) continue
            commands += DrawCommand(
                sortY = screenY + tileHeight,
                sortX = screenX + tileWidth / 2f,
                stableOrder = stableOrder++,
                bitmap = bitmap,
                drawX = drawX,
                drawY = drawY,
                alpha = 255,
                additiveBlend = (tile.animationFrame and 0x80) != 0
            )
        }
        if (player != null) {
            val screenX = centerX + (player.x - camX) * tileWidth
            val screenY = centerY + (player.y - camY) * tileHeight
            val bitmap = player.bitmap
            val origin = playerSpriteOrigin(screenX, screenY, player.offsetX, player.offsetY)
            commands += DrawCommand(
                sortY = screenY + tileHeight,
                sortX = screenX + tileWidth / 2f,
                stableOrder = stableOrder,
                bitmap = bitmap,
                // WIL HotX/HotY are the actor's draw origin offsets. The original
                // client draws the frame at actor screen position + hotspot; do not
                // additionally center or bottom-align the bitmap by its dimensions.
                drawX = origin.first,
                drawY = origin.second,
                alpha = 255,
                additiveBlend = false
            )
        }

        commands.sortWith(compareBy<DrawCommand> { it.sortY }
            .thenBy { it.sortX }
            .thenBy { it.stableOrder })
        commands.forEach { command ->
            paint.alpha = command.alpha
            paint.xfermode = if (command.additiveBlend) ADDITIVE_BLEND else null
            val bitmap = command.bitmap
            if (bitmap != null) {
                paint.color = android.graphics.Color.WHITE
                canvas.drawBitmap(bitmap, command.drawX, command.drawY, paint)
            } else {
                paint.color = android.graphics.Color.rgb(220, 195, 150)
                canvas.drawCircle(command.drawX, command.drawY, 13f, paint)
            }
        }
        paint.xfermode = null
        paint.alpha = 255
    }

    private fun visible(x: Float, y: Float) =
        x >= -tileWidth && x <= LOGICAL_WIDTH + tileWidth &&
            y >= -tileHeight && y <= LOGICAL_HEIGHT + tileHeight

    private fun layerId(tile: SmTile, layer: Int, animationFrame: Long): Int = when (layer) {
        0 -> (tile.background and 0x7fff) - 1
        1 -> tile.middle - 1
        else -> MapLibraryResolver.foregroundFrameId(tile, animationFrame)
    }

    companion object {
        private val ADDITIVE_BLEND = PorterDuffXfermode(PorterDuff.Mode.ADD)
        private const val LOGICAL_WIDTH = 960f
        private const val LOGICAL_HEIGHT = 540f


    }
}
