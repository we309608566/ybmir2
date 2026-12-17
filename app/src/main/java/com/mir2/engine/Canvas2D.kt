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

    companion object {
        const val LOGICAL_WIDTH = 960f
        const val LOGICAL_HEIGHT = 540f
    }
}
