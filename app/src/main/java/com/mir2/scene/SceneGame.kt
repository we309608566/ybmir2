package com.mir2.scene

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.mir2.ui.HudJoystick
import com.mir2.ui.WalkRunToggle
import com.mir2.ui.SkillBar
import com.mir2.ui.InventoryGrid

class SceneGame(
    private val onMove: (direction: Int, x: Int, y: Int, running: Boolean) -> Unit = { _, _, _, _ -> },
    private val mapRenderer: MapSceneRenderer? = null
) : Scene {
    val joystick = HudJoystick()
    val walkRun = WalkRunToggle()
    val skillBar = SkillBar()
    val inventory = InventoryGrid()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    var playerX = 100f
        private set
    var playerY = 100f
        private set
    private var movementSendAccumulator = 0L

    fun pointerDown(x: Float, y: Float): Boolean {
        if (walkRun.hit(x, y)) return true
        return joystick.pointerDown(x, y)
    }

    fun pointerMove(x: Float, y: Float) { joystick.pointerMove(x, y) }
    fun pointerUp() { joystick.pointerUp() }

    override fun update(deltaNanos: Long) {
        val v = joystick.vector
        if (!v.active) { movementSendAccumulator = 0L; return }
        val speed = if (walkRun.isRunning) 0.11f else 0.055f
        val dtMs = deltaNanos / 1_000_000f
        playerX = (playerX + v.x * speed * dtMs).coerceIn(0f, 255f)
        playerY = (playerY + v.y * speed * dtMs).coerceIn(0f, 255f)
        movementSendAccumulator += deltaNanos
        if (movementSendAccumulator >= 200_000_000L) {
            movementSendAccumulator %= 200_000_000L
            onMove(v.direction8, playerX.toInt(), playerY.toInt(), walkRun.isRunning)
        }
    }

    override fun draw(canvas: Canvas) {
        if (mapRenderer != null) {
            mapRenderer.draw(canvas, playerX, playerY)
        } else {
            canvas.drawColor(Color.BLACK)
            paint.color = Color.rgb(220, 195, 150)
            paint.textSize = 18f
            paint.textAlign = Paint.Align.CENTER
            canvas.drawText("比奇地图资源尚未加载", 480f, 270f, paint)
            paint.textAlign = Paint.Align.LEFT
        }
        paint.color = Color.rgb(220, 195, 150)
        canvas.drawCircle(480f, 270f, 13f, paint)
        paint.textSize = 15f
        canvas.drawText("测试勇者  HP 100/100  MP 50/50", 18f, 26f, paint)
        joystick.draw(canvas)
        walkRun.draw(canvas)
        skillBar.draw(canvas)
        inventory.draw(canvas)
    }
}
