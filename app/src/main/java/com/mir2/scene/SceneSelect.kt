package com.mir2.scene

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Bitmap

class SceneSelect(private val onEnter: () -> Unit, private val onBack: () -> Unit = {}, private val frameFor: (String, Int) -> Bitmap? = { _, _ -> null }) : Scene {
    private val enter = RectF(380f, 330f, 580f, 390f)
    private val back = RectF(380f, 410f, 580f, 460f)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun update(deltaNanos: Long) = Unit
    override fun draw(canvas: Canvas) {
        canvas.drawColor(Color.rgb(22, 17, 12))
        val background = frameFor("Prguse2", 256) ?: frameFor("ui3", 0)
        if (background != null) {
            val scale = minOf(960f / background.width, 540f / background.height)
            val width = background.width * scale
            val height = background.height * scale
            canvas.drawBitmap(background, null, RectF((960f - width) / 2f, (540f - height) / 2f,
                (960f + width) / 2f, (540f + height) / 2f), paint)
        }
        paint.color = Color.rgb(205, 183, 136)
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 30f
        canvas.drawText("选择服务器", 480f, 150f, paint)
        paint.textSize = 22f
        canvas.drawText("比奇", 480f, 240f, paint)
        val enterButton = frameFor("Prguse2", 286)
        paint.color = Color.rgb(88, 62, 36)
        if (enterButton != null) canvas.drawBitmap(enterButton, null, enter, paint)
        else canvas.drawRoundRect(enter, 8f, 8f, paint)
        canvas.drawRoundRect(back, 8f, 8f, paint)
        paint.color = Color.WHITE
        paint.textSize = 19f
        if (enterButton == null) canvas.drawText("进入游戏", enter.centerX(), enter.centerY() + 7f, paint)
        canvas.drawText("返回", back.centerX(), back.centerY() + 7f, paint)
    }
    override fun onTap(x: Float, y: Float): Boolean {
        if (enter.contains(x, y)) { onEnter(); return true }
        if (back.contains(x, y)) { onBack(); return true }
        return false
    }
}
