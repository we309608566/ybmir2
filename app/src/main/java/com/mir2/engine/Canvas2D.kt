package com.mir2.engine

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint

class Canvas2D {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    fun begin(canvas: Canvas, drawScene: (Canvas, Paint) -> Unit) {
        canvas.drawColor(Color.BLACK)
        val scale = minOf(canvas.width / LOGICAL_WIDTH, canvas.height / LOGICAL_HEIGHT)
        val offsetX = (canvas.width - LOGICAL_WIDTH * scale) / 2f
        val offsetY = (canvas.height - LOGICAL_HEIGHT * scale) / 2f
        canvas.save()
        canvas.translate(offsetX, offsetY)
        canvas.scale(scale, scale)
        drawScene(canvas, paint)
        canvas.restore()
    }

    fun containsScreenPoint(x: Float, y: Float, viewWidth: Int, viewHeight: Int): Boolean {
        if (viewWidth <= 0 || viewHeight <= 0 || !x.isFinite() || !y.isFinite()) return false
        val scale = minOf(viewWidth / LOGICAL_WIDTH, viewHeight / LOGICAL_HEIGHT)
        if (scale <= 0f || !scale.isFinite()) return false
        val offsetX = (viewWidth - LOGICAL_WIDTH * scale) / 2f
        val offsetY = (viewHeight - LOGICAL_HEIGHT * scale) / 2f
        return x >= offsetX && x < offsetX + LOGICAL_WIDTH * scale &&
            y >= offsetY && y < offsetY + LOGICAL_HEIGHT * scale
    }

    fun toLogical(x: Float, y: Float, viewWidth: Int, viewHeight: Int): Pair<Float, Float> {
        require(viewWidth > 0 && viewHeight > 0) { "Surface dimensions must be positive" }
        val scale = minOf(viewWidth / LOGICAL_WIDTH, viewHeight / LOGICAL_HEIGHT)
        require(scale > 0f && scale.isFinite()) { "Invalid canvas scale: $scale" }
        val offsetX = (viewWidth - LOGICAL_WIDTH * scale) / 2f
        val offsetY = (viewHeight - LOGICAL_HEIGHT * scale) / 2f
        return ((x - offsetX) / scale) to ((y - offsetY) / scale)
    }

    /** Keep an active drag inside the authored scene while it crosses the letterbox edge. */
    fun toLogicalClamped(x: Float, y: Float, viewWidth: Int, viewHeight: Int): Pair<Float, Float> {
        val (logicalX, logicalY) = toLogical(x, y, viewWidth, viewHeight)
        return logicalX.coerceIn(0f, LOGICAL_WIDTH) to logicalY.coerceIn(0f, LOGICAL_HEIGHT)
    }

    companion object {
        const val LOGICAL_WIDTH = 960f
        const val LOGICAL_HEIGHT = 540f
    }
}
