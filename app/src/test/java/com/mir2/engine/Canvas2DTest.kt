package com.mir2.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Canvas2DTest {
    private val canvas = Canvas2D()

    @Test
    fun rejectsTouchesInWideScreenLetterbox() {
        assertFalse(canvas.containsScreenPoint(20f, 180f, 800, 360))
        assertTrue(canvas.containsScreenPoint(400f, 180f, 800, 360))
        assertFalse(canvas.containsScreenPoint(780f, 180f, 800, 360))
    }

    @Test
    fun rejectsTouchesInPortraitLetterbox() {
        assertFalse(canvas.containsScreenPoint(180f, 20f, 360, 800))
        assertTrue(canvas.containsScreenPoint(180f, 400f, 360, 800))
        assertFalse(canvas.containsScreenPoint(180f, 780f, 360, 800))
    }

    @Test
    fun clampsActiveDragToSceneBounds() {
        val topLeft = canvas.toLogicalClamped(0f, -20f, 800, 360)
        val bottomRight = canvas.toLogicalClamped(800f, 380f, 800, 360)
        assertEquals(0f, topLeft.first, 0.001f)
        assertEquals(0f, topLeft.second, 0.001f)
        assertEquals(Canvas2D.LOGICAL_WIDTH, bottomRight.first, 0.001f)
        assertEquals(Canvas2D.LOGICAL_HEIGHT, bottomRight.second, 0.001f)
    }

    @Test
    fun rejectsInvalidSurfaceAndNonFiniteScreenCoordinates() {
        assertFalse(canvas.containsScreenPoint(10f, 10f, 0, 360))
        assertFalse(canvas.containsScreenPoint(Float.NaN, 10f, 800, 360))
        assertFalse(canvas.containsScreenPoint(10f, Float.POSITIVE_INFINITY, 800, 360))
    }
}
