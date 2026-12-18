package com.mir2.ui

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import kotlin.math.hypot
import com.mir2.shared.MovementCodec

/**
 * Touch joystick and walk/run toggle for the in-game HUD.
 * Coordinates are in the 960x540 logical canvas space.
 *
 * Input state is intentionally free of Android graphics objects so it can be
 * exercised by local JVM unit tests. Paint instances are created only by draw().
 */
class HudJoystick(
    private val centerX: Float = 92f,
    private val centerY: Float = 438f,
    private val radius: Float = 58f,
    private val knobRadius: Float = 23f
) {
    data class Vector(val x: Float, val y: Float) {
        val active: Boolean get() = hypot(x, y) > 0.12f
        val direction8: Int get() = MovementCodec.direction8(x, y)
    }

    @Volatile var vector: Vector = Vector(0f, 0f)
        private set
    @Volatile var isPressed: Boolean = false
        private set
    @Volatile private var activePointerId: Int = -1

    fun pointerDown(pointerId: Int, x: Float, y: Float): Boolean {
        if (isPressed || !x.isFinite() || !y.isFinite() ||
            hypot(x - centerX, y - centerY) > radius * 1.45f
        ) return false
        activePointerId = pointerId
        isPressed = true
        update(x, y)
        return true
    }

    fun pointerMove(pointerId: Int, x: Float, y: Float) {
        if (isPressed && pointerId == activePointerId && x.isFinite() && y.isFinite()) update(x, y)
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
        vector = normalizedJoystickVector(x - centerX, y - centerY, radius)
    }

    fun draw(canvas: Canvas) {
        val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(105, 20, 20, 20)
            style = Paint.Style.FILL
        }
        val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(190, 205, 190, 150)
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        val knobPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(185, 220, 210, 185)
            style = Paint.Style.FILL
        }
        canvas.drawCircle(centerX, centerY, radius, basePaint)
        canvas.drawCircle(centerX, centerY, radius, rimPaint)
        canvas.drawCircle(centerX + vector.x * radius, centerY + vector.y * radius, knobRadius, knobPaint)
    }
}

/** Walk/run state is explicit so the network movement command can encode it. */
class WalkRunToggle(
    private val left: Float = 166f,
    private val top: Float = 475f,
    private val right: Float = 258f,
    private val bottom: Float = 520f
) {
    enum class Mode { WALK, RUN }
    @Volatile var mode: Mode = Mode.WALK
        private set
    val isRunning: Boolean get() = mode == Mode.RUN

    fun hit(x: Float, y: Float): Boolean {
        if (!x.isFinite() || !y.isFinite() || x < left || x >= right || y < top || y >= bottom) return false
        mode = if (mode == Mode.WALK) Mode.RUN else Mode.WALK
        return true
    }

    fun draw(canvas: Canvas) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isRunning) Color.argb(220, 135, 80, 35) else Color.argb(210, 55, 65, 55)
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(left, top, right, bottom, 9f, 9f, paint)
        paint.color = Color.WHITE
        paint.textSize = 18f
        paint.textAlign = Paint.Align.CENTER
        canvas.drawText(if (isRunning) "RUN" else "WALK", (left + right) / 2f, (top + bottom) / 2f + 6f, paint)
    }
}
