package com.mir2.ui

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import com.mir2.res.MapData

class MiniMap(
    private val map: MapData,
    private val bounds: RectF = RectF(810f, 18f, 944f, 112f)
) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    fun draw(canvas: Canvas, playerX: Float, playerY: Float) {
        paint.color = Color.argb(205, 18, 18, 18)
        canvas.drawRect(bounds, paint)
        val inner = RectF(bounds.left + 4f, bounds.top + 4f, bounds.right - 4f, bounds.bottom - 4f)
        val scaleX = inner.width() / map.width
        val scaleY = inner.height() / map.height
        val stepX = (1f / scaleX).toInt().coerceAtLeast(1)
        val stepY = (1f / scaleY).toInt().coerceAtLeast(1)
        var y = 0
        while (y < map.height) {
            var x = 0
            while (x < map.width) {
                paint.color = if (map.isWalkable(x, y)) Color.rgb(82, 105, 69) else Color.rgb(48, 45, 42)
                val left = inner.left + x * scaleX
                val top = inner.top + y * scaleY
                canvas.drawRect(left, top, left + scaleX.coerceAtLeast(1f), top + scaleY.coerceAtLeast(1f), paint)
                x += stepX
            }
            y += stepY
        }
        val markerX = inner.left + playerX.coerceIn(0f, map.width.toFloat()) * scaleX
        val markerY = inner.top + playerY.coerceIn(0f, map.height.toFloat()) * scaleY
        paint.color = Color.YELLOW
        canvas.drawCircle(markerX, markerY, 3f, paint)
        paint.color = Color.rgb(190, 165, 120)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.5f
        canvas.drawRect(bounds, paint)
        paint.style = Paint.Style.FILL
    }
}
