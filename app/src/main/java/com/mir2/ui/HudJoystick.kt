package com.mir2.ui

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import kotlin.math.hypot

/**
 * Touch joystick and walk/run toggle for the in-game HUD.
 * Coordinates are in the 960x540 logical canvas space.
 */
class HudJoystick(
    private val centerX: Float = 92f,
    private val centerY: Float = 438f,
    private val radius: Float = 58f,
    private val knobRadius: Float = 23f
) {
    data class Vector(val x: Float, val y: Float) {
        val active: Boolean get() = hypot(x, y) > 0.12f
        val direction8: Int
            get() {
                if (!active) return -1
                val angle = Math.toDegrees(kotlin.math.atan2(y.toDouble(), x.toDouble()))
                return (((angle + 90.0 + 360.0 + 22.5) % 360.0) / 45.0).toInt() % 8
            }
    }

    private val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(105, 20, 20, 20)
        style = Paint.Style.FILL
    }
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(190, 205, 190, 150)
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }
    private val knobPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(185, 220, 210, 185)
        style = Paint.Style.FILL
    }

    @Volatile var vector: Vector = Vector(0f, 0f)
        private set
    @Volatile var isPressed: Boolean = false
        private set
    @Volatile private var activePointerId: Int = -1

    fun pointerDown(pointerId: Int, x: Float, y: Float): Boolean {
        if (isPressed || hypot(x - centerX, y - centerY) > radius * 1.45f) return false
        activePointerId = pointerId
        isPressed = true
        update(x, y)
        return true
    }

    fun pointerMove(pointerId: Int, x: Float, y: Float) {
        if (isPressed && pointerId == activePointerId) update(x, y)
    }

    fun pointerUp(pointerId: Int) {
        if (!isPressed || pointerId != activePointerId) return
        activePointerId = -1
        isPressed = false
        vector = Vector(0f, 0f)
    }

    fun pointerUp() {
        activePointerId = -1
        isPressed = false
        vector = Vector(0f, 0f)
    }

    private fun update(x: Float, y: Float) {
        val dx = x - centerX
        val dy = y - centerY
        val distance = hypot(dx, dy).coerceAtMost(radius)
        val nx = if (distance == 0f) 0f else dx / hypot(dx, dy)
        val ny = if (distance == 0f) 0f else dy / hypot(dx, dy)
        vector = Vector(nx * (distance / radius), ny * (distance / radius))
    }

    fun draw(canvas: Canvas) {
        canvas.drawCircle(centerX, centerY, radius, basePaint)
        canvas.drawCircle(centerX, centerY, radius, rimPaint)
        canvas.drawCircle(centerX + vector.x * radius, centerY + vector.y * radius, knobRadius, knobPaint)
    }
}

/** Walk/run state is explicit so the network movement command can encode it. */
class WalkRunToggle(
    private val bounds: RectF = RectF(166f, 475f, 258f, 520f)
) {
    enum class Mode { WALK, RUN }
    @Volatile var mode: Mode = Mode.WALK
        private set
    val isRunning: Boolean get() = mode == Mode.RUN

    fun hit(x: Float, y: Float): Boolean {
        if (!bounds.contains(x, y)) return false
        mode = if (mode == Mode.WALK) Mode.RUN else Mode.WALK
        return true
    }

    fun draw(canvas: Canvas) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isRunning) Color.argb(220, 135, 80, 35) else Color.argb(210, 55, 65, 55)
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(bounds, 9f, 9f, paint)
        paint.color = Color.WHITE
        paint.textSize = 18f
        paint.textAlign = Paint.Align.CENTER
        canvas.drawText(if (isRunning) "RUN" else "WALK", bounds.centerX(), bounds.centerY() + 6f, paint)
    }
}
