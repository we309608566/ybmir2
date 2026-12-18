package com.mir2.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class JoystickMathTest {
    @Test
    fun normalizesAndClampsPointerVector() {
        val vector = normalizedJoystickVector(30f, 40f, 50f)
        assertEquals(0.6f, vector.x, 0.0001f)
        assertEquals(0.8f, vector.y, 0.0001f)
    }

    @Test
    fun clampsLongPointerMovementToJoystickRadius() {
        val vector = normalizedJoystickVector(300f, 400f, 50f)
        assertEquals(0.6f, vector.x, 0.0001f)
        assertEquals(0.8f, vector.y, 0.0001f)
    }

    @Test
    fun rejectsNonFiniteAndZeroDisplacements() {
        for ((x, y) in listOf(Float.NaN to 1f, 1f to Float.POSITIVE_INFINITY, 0f to 0f)) {
            val vector = normalizedJoystickVector(x, y, 50f)
            assertEquals(0f, vector.x, 0f)
            assertEquals(0f, vector.y, 0f)
        }
    }

    @Test
    fun rejectsInvalidRadius() {
        for (radius in listOf(0f, -1f, Float.NaN, Float.POSITIVE_INFINITY)) {
            var rejected = false
            try {
                normalizedJoystickVector(1f, 1f, radius)
            } catch (_: IllegalArgumentException) {
                rejected = true
            }
            assertEquals(true, rejected)
        }
    }
}
