package com.mir2.ui

import android.graphics.Canvas
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF

data class InventoryItem(val itemId: Int, val count: Int, val stdMode: Int, val iconHandle: Int)

class InventoryGrid(
    private val outer: RectF = RectF(690f, 90f, 930f, 420f),
    private val columns: Int = 5,
    private val rows: Int = 6,
    private val cellSize: Float = 42f,
    private val gap: Float = 4f,
    private val bitmapFor: (Int) -> Bitmap? = { null }
) {
    private val items = MutableList<InventoryItem?>(columns * rows) { null }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    @Synchronized fun setItems(value: List<InventoryItem>) {
        for (i in items.indices) items[i] = value.getOrNull(i)
    }

    @Synchronized fun hitSlot(x: Float, y: Float): Int? {
        if (!outer.contains(x, y)) return null
        for (i in items.indices) if (innerRect(i).contains(x, y)) return i
        return null
    }

    @Synchronized fun itemAt(x: Float, y: Float): InventoryItem? = hitSlot(x, y)?.let { items[it] }

    @Synchronized fun draw(canvas: Canvas) {
        paint.color = Color.argb(215, 28, 23, 18)
        canvas.drawRoundRect(outer, 8f, 8f, paint)
        for (i in items.indices) {
            val cell = innerRect(i)
            paint.color = Color.argb(210, 105, 88, 62)
            canvas.drawRect(cell, paint)
            paint.color = Color.argb(220, 188, 164, 117)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1f
            canvas.drawRect(cell, paint)
            paint.style = Paint.Style.FILL
            items[i]?.let { item ->
                val bitmap = bitmapFor(item.iconHandle)
                if (bitmap != null) {
                    canvas.drawBitmap(bitmap, null, RectF(cell.left + 3f, cell.top + 3f, cell.right - 3f, cell.bottom - 3f), paint)
                }
                paint.color = Color.WHITE
                paint.textSize = 12f
                canvas.drawText(item.count.toString(), cell.left + 4f, cell.bottom - 4f, paint)
            }
        }
    }

    private fun innerRect(index: Int): RectF {
        val col = index % columns
        val row = index / columns
        val startX = outer.left + (outer.width() - (columns * cellSize + (columns - 1) * gap)) / 2f
        val startY = outer.top + 34f
        return RectF(
            startX + col * (cellSize + gap), startY + row * (cellSize + gap),
            startX + col * (cellSize + gap) + cellSize, startY + row * (cellSize + gap) + cellSize
        )
    }
}
