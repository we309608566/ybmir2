package com.mir2.engine

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint

/**
 * Draws the 960x540 authored scene inside the original centered 1024x600
 * viewport. Rendering and touch mapping intentionally share identical math.
 */
class Canvas2D {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    fun begin(canvas: Canvas, drawScene: (Canvas, Paint) -> Unit) {
        canvas.drawColor(Color.BLACK)
        val scale = viewportScale(canvas.width, canvas.height)
        if (scale <= 0f || !scale.isFinite()) return
        canvas.save()
        canvas.translate(viewportOffsetX(canvas.width, scale), viewportOffsetY(canvas.height, scale))
        canvas.scale(scale, scale)
        canvas.translate(SCENE_OFFSET_X, SCENE_OFFSET_Y)
        drawScene(canvas, paint)
        canvas.restore()
    }

    fun containsScreenPoint(x: Float, y: Float, viewWidth: Int, viewHeight: Int): Boolean {
        if (viewWidth <= 0 || viewHeight <= 0 || !x.isFinite() || !y.isFinite()) return false
        val scale = viewportScale(viewWidth, viewHeight)
        if (scale <= 0f || !scale.isFinite()) return false
        val left = viewportOffsetX(viewWidth, scale) + SCENE_OFFSET_X * scale
        val top = viewportOffsetY(viewHeight, scale) + SCENE_OFFSET_Y * scale
        val right = left + LOGICAL_WIDTH * scale
        val bottom = top + LOGICAL_HEIGHT * scale
        return x >= left && x < right && y >= top && y < bottom
    }

    fun toLogical(x: Float, y: Float, viewWidth: Int, viewHeight: Int): Pair<Float, Float> {
        require(viewWidth > 0 && viewHeight > 0) { "Surface dimensions must be positive" }
        val scale = viewportScale(viewWidth, viewHeight)
        require(scale > 0f && scale.isFinite()) { "Invalid canvas scale: $scale" }
        val viewportX = (x - viewportOffsetX(viewWidth, scale)) / scale
        val viewportY = (y - viewportOffsetY(viewHeight, scale)) / scale
        return (viewportX - SCENE_OFFSET_X) to (viewportY - SCENE_OFFSET_Y)
    }

    /** Keep an active drag inside the authored scene while it crosses the letterbox edge. */
    fun toLogicalClamped(x: Float, y: Float, viewWidth: Int, viewHeight: Int): Pair<Float, Float> {
        val (logicalX, logicalY) = toLogical(x, y, viewWidth, viewHeight)
        return logicalX.coerceIn(0f, LOGICAL_WIDTH) to logicalY.coerceIn(0f, LOGICAL_HEIGHT)
    }

    private fun viewportScale(width: Int, height: Int): Float {
        if (width <= 0 || height <= 0) return 0f
        return minOf(width / VIEWPORT_WIDTH, height / VIEWPORT_HEIGHT)
    }

    private fun viewportOffsetX(width: Int, scale: Float) = (width - VIEWPORT_WIDTH * scale) / 2f
    private fun viewportOffsetY(height: Int, scale: Float) = (height - VIEWPORT_HEIGHT * scale) / 2f

    companion object {
        const val VIEWPORT_WIDTH = 1024f
        const val VIEWPORT_HEIGHT = 600f
        const val LOGICAL_WIDTH = 960f
        const val LOGICAL_HEIGHT = 540f
        const val SCENE_OFFSET_X = (VIEWPORT_WIDTH - LOGICAL_WIDTH) / 2f
        const val SCENE_OFFSET_Y = (VIEWPORT_HEIGHT - LOGICAL_HEIGHT) / 2f
    }
}
