package com.mir2.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HudInputTest {
    @Test
    fun joystickRejectsTouchesOutsideItsActivationRadius() {
        val joystick = HudJoystick()
        assertFalse(joystick.pointerDown(1, 250f, 438f))
        assertFalse(joystick.isPressed)
        assertFalse(joystick.vector.active)
    }

    @Test
    fun joystickKeepsOwnershipUntilTheActivePointerReleases() {
        val joystick = HudJoystick()
        assertTrue(joystick.pointerDown(7, 92f, 438f))
        assertFalse(joystick.pointerDown(8, 92f, 438f))

        joystick.pointerMove(8, 150f, 438f)
        assertFalse(joystick.vector.active)

        joystick.pointerMove(7, 150f, 438f)
        assertTrue(joystick.vector.active)

        joystick.pointerUp(8)
        assertTrue(joystick.isPressed)
        joystick.pointerUp(7)
        assertFalse(joystick.isPressed)
        assertFalse(joystick.vector.active)
    }

    @Test
    fun walkRunToggleChangesModeOnlyWhenHit() {
        val toggle = WalkRunToggle()
        assertFalse(toggle.isRunning)
        assertFalse(toggle.hit(100f, 100f))
        assertFalse(toggle.isRunning)

        assertTrue(toggle.hit(180f, 490f))
        assertTrue(toggle.isRunning)
        assertTrue(toggle.hit(180f, 490f))
        assertFalse(toggle.isRunning)
    }
}
