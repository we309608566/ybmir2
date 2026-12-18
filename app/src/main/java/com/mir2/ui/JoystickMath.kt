package com.mir2.ui

import kotlin.math.hypot

/** Returns a finite, radius-clamped joystick vector for raw pointer displacement. */
internal fun normalizedJoystickVector(dx: Float, dy: Float, radius: Float): HudJoystick.Vector {
    require(radius.isFinite() && radius > 0f) { "Joystick radius must be finite and positive" }
    if (!dx.isFinite() || !dy.isFinite()) return HudJoystick.Vector(0f, 0f)
    val length = hypot(dx, dy)
    if (!length.isFinite() || length == 0f) return HudJoystick.Vector(0f, 0f)
    val magnitude = length.coerceAtMost(radius) / radius
    return HudJoystick.Vector(dx / length * magnitude, dy / length * magnitude)
}
