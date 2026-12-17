package com.mir2.scene

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF

class SceneSelect(private val onEnter: () -> Unit) : Scene {
    private val enter = RectF(380f, 330f, 580f, 390f)
    private val back = RectF(380f, 410f, 580f, 460f)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun update(deltaNanos: Long) = Unit
    override fun draw(canvas: Canvas) {
        canvas.drawColor(Color.rgb(22, 17, 12))
        paint.color = Color.rgb(205, 183, 136)
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 30f
        canvas.drawText("选择服务器", 480f, 150f, paint)
        paint.textSize = 22f
        canvas.drawText("比奇", 480f, 240f, paint)
        paint.color = Color.rgb(88, 62, 36)
        canvas.drawRoundRect(enter, 8f, 8f, paint)
        canvas.drawRoundRect(back, 8f, 8f, paint)
        paint.color = Color.WHITE
        paint.textSize = 19f
        canvas.drawText("进入游戏", enter.centerX(), enter.centerY() + 7f, paint)
        canvas.drawText("返回", back.centerX(), back.centerY() + 7f, paint)
    }
    override fun onTap(x: Float, y: Float): Boolean {
        if (enter.contains(x, y)) { onEnter(); return true }
        return back.contains(x, y)
    }
}
