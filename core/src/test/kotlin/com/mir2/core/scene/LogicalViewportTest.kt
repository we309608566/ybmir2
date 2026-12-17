package com.mir2.core.scene

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Test

class LogicalViewportTest {
    @Test
    fun fitsAndCentersCanvasWithLetterbox() {
        val viewport = LogicalViewport()
        viewport.configure(2400, 1080)

        assertEquals(2.25f, viewport.scale, 0.0001f)
        assertEquals(480f, viewport.bounds.left, 0.0001f)
        assertEquals(0f, viewport.bounds.top, 0.0001f)
        assertEquals(1440f, viewport.bounds.width, 0.0001f)
        assertEquals(1080f, viewport.bounds.height, 0.0001f)
    }

    @Test
    fun rejectsTouchesInLetterboxAndMapsCanvasCoordinates() {
        val viewport = LogicalViewport()
        viewport.configure(2400, 1080)

        assertNull(viewport.screenToLogical(ScreenPoint(100f, 500f)))
        val logical = viewport.screenToLogical(ScreenPoint(480f, 0f))
        assertNotNull(logical)
        assertEquals(0f, logical!!.x, 0.0001f)
        assertEquals(0f, logical.y, 0.0001f)

        val screen = viewport.logicalToScreen(LogicalPoint(320f, 240f))
        assertEquals(1200f, screen.x, 0.0001f)
        assertEquals(540f, screen.y, 0.0001f)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsZeroSizedSurface() {
        LogicalViewport().configure(0, 480)
    }
}
