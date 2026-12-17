package com.mir2.scene

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF

class SceneLogin(private val onLogin: () -> Unit, private val onSettings: () -> Unit = {}) : Scene {
    private val button = RectF(405f, 350f, 555f, 405f)
    private val settings = RectF(680f, 450f, 920f, 510f)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    @Volatile private var statusText: String = ""

    fun showStatus(value: String) { statusText = value }

    override fun update(deltaNanos: Long) = Unit

    override fun draw(canvas: Canvas) {
        canvas.drawColor(Color.rgb(18, 14, 10))
        paint.color = Color.rgb(196, 172, 122)
        paint.textSize = 34f
        paint.textAlign = Paint.Align.CENTER
        canvas.drawText("MIR2", 480f, 145f, paint)
        paint.textSize = 19f
        paint.textAlign = Paint.Align.LEFT
        canvas.drawText("账号", 335f, 245f, paint)
        canvas.drawText("123456", 410f, 245f, paint)
        canvas.drawText("密码", 335f, 295f, paint)
        canvas.drawText("••••••", 410f, 295f, paint)
        paint.color = Color.rgb(88, 62, 36)
        canvas.drawRoundRect(button, 8f, 8f, paint)
        paint.color = Color.WHITE
        paint.textAlign = Paint.Align.CENTER
        canvas.drawText("登录", button.centerX(), button.centerY() + 7f, paint)
        paint.textAlign = Paint.Align.LEFT
        paint.color = Color.rgb(170, 150, 112)
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 15f
        canvas.drawText("服务器设置", settings.centerX(), settings.centerY() + 5f, paint)
        if (statusText.isNotEmpty()) {
            paint.color = Color.rgb(220, 105, 85)
            paint.textSize = 17f
            canvas.drawText(statusText, 480f, 435f, paint)
        }
        paint.textAlign = Paint.Align.LEFT
    }

    override fun onTap(x: Float, y: Float): Boolean {
        if (settings.contains(x, y)) { onSettings(); return true }
        if (!button.contains(x, y)) return false
        onLogin()
        return true
    }
}
