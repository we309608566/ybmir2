package com.mir2.ui

import android.graphics.Canvas
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF

data class MagicSlot(val magicId: Int, val iconHandle: Int, val enabled: Boolean = true)

class SkillBar(
    private val left: Float = 385f,
    private val top: Float = 480f,
    private val slotSize: Float = 42f,
    private val gap: Float = 4f,
    private val bitmapFor: (Int) -> Bitmap? = { null }
) {
    private val slots = MutableList<MagicSlot?>(6) { null }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    @Synchronized fun setMagicList(serverMagic: List<MagicSlot>) {
        for (i in slots.indices) slots[i] = serverMagic.getOrNull(i)
    }

    @Synchronized fun slotAt(x: Float, y: Float): Int? {
        for (i in slots.indices) {
            val rect = rect(i)
            if (rect.contains(x, y)) return i
        }
        return null
    }

    @Synchronized fun magicAt(x: Float, y: Float): MagicSlot? = slotAt(x, y)?.let { slots[it] }

    @Synchronized fun draw(canvas: Canvas) {
        for (i in slots.indices) {
            val rect = rect(i)
            paint.color = Color.argb(205, 25, 22, 18)
            canvas.drawRoundRect(rect, 4f, 4f, paint)
            paint.color = Color.argb(220, 178, 153, 105)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.5f
            canvas.drawRoundRect(rect, 4f, 4f, paint)
            paint.style = Paint.Style.FILL
            val slot = slots[i]
            if (slot == null || !slot.enabled) {
                paint.color = Color.argb(100, 120, 120, 120)
                canvas.drawRect(rect.left + 4, rect.top + 4, rect.right - 4, rect.bottom - 4, paint)
            } else {
                val bitmap = bitmapFor(slot.iconHandle)
                if (bitmap != null) {
                    canvas.drawBitmap(bitmap, null, RectF(rect.left + 4f, rect.top + 4f, rect.right - 4f, rect.bottom - 4f), paint)
                } else {
                    paint.color = Color.WHITE
                    paint.textSize = 12f
                    canvas.drawText(slot.magicId.toString(), rect.left + 5, rect.bottom - 5, paint)
                }
            }
        }
    }

    private fun rect(index: Int) = RectF(
        left + index * (slotSize + gap), top,
        left + index * (slotSize + gap) + slotSize, top + slotSize
    )
}
