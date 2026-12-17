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

    fun toLogical(x: Float, y: Float, viewWidth: Int, viewHeight: Int): Pair<Float, Float> {
        val scale = minOf(viewWidth / LOGICAL_WIDTH, viewHeight / LOGICAL_HEIGHT)
        val offsetX = (viewWidth - LOGICAL_WIDTH * scale) / 2f
        val offsetY = (viewHeight - LOGICAL_HEIGHT * scale) / 2f
        return ((x - offsetX) / scale) to ((y - offsetY) / scale)
    }

    companion object {
        const val LOGICAL_WIDTH = 960f
        const val LOGICAL_HEIGHT = 540f
    }
}
