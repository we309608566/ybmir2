package com.mir2.scene

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.mir2.ui.HudJoystick
import com.mir2.ui.WalkRunToggle

class SceneGame : Scene {
    val joystick = HudJoystick()
    val walkRun = WalkRunToggle()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    var playerX = 100f
        private set
    var playerY = 100f
        private set

    fun pointerDown(x: Float, y: Float): Boolean {
        if (walkRun.hit(x, y)) return true
        return joystick.pointerDown(x, y)
    }

    fun pointerMove(x: Float, y: Float) { joystick.pointerMove(x, y) }
    fun pointerUp() { joystick.pointerUp() }

    override fun update(deltaNanos: Long) {
        val v = joystick.vector
        if (!v.active) return
        val speed = if (walkRun.isRunning) 0.11f else 0.055f
        val dtMs = deltaNanos / 1_000_000f
        playerX = (playerX + v.x * speed * dtMs).coerceIn(0f, 255f)
        playerY = (playerY + v.y * speed * dtMs).coerceIn(0f, 255f)
    }

    override fun draw(canvas: Canvas) {
        canvas.drawColor(Color.rgb(25, 50, 29))
        paint.color = Color.rgb(50, 82, 43)
        for (y in 0..8) for (x in 0..15) {
            val left = x * 64f
            val top = y * 64f
            canvas.drawRect(left, top, left + 62f, top + 62f, paint)
        }
        paint.color = Color.rgb(220, 195, 150)
        canvas.drawCircle(480f, 270f, 13f, paint)
        paint.textSize = 15f
        canvas.drawText("测试勇者  HP 100/100  MP 50/50", 18f, 26f, paint)
        joystick.draw(canvas)
        walkRun.draw(canvas)
    }
}
