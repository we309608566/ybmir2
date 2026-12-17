package com.mir2.scene

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF

class SceneSelectChar(private val onStart: () -> Unit) : Scene {
    private val start = RectF(390f, 390f, 570f, 450f)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun update(deltaNanos: Long) = Unit
    override fun draw(canvas: Canvas) {
        canvas.drawColor(Color.rgb(24, 18, 13))
        paint.color = Color.rgb(205, 183, 136)
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 28f
        canvas.drawText("选择角色", 480f, 140f, paint)
        paint.textSize = 21f
        canvas.drawText("测试勇者  ·  战士  ·  Lv.1", 480f, 260f, paint)
        paint.color = Color.rgb(88, 62, 36)
        canvas.drawRoundRect(start, 8f, 8f, paint)
        paint.color = Color.WHITE
        paint.textSize = 20f
        canvas.drawText("开始游戏", start.centerX(), start.centerY() + 7f, paint)
    }
    override fun onTap(x: Float, y: Float): Boolean {
        if (!start.contains(x, y)) return false
        onStart()
        return true
    }
}
