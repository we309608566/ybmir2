package com.mir2.core.scene

import org.junit.Assert.*
import org.junit.Test

class HotZoneViewportTest {
    @Test fun sameLogicalPointAcrossPhoneTabletAndFoldableShapes() {
        val viewports = listOf(
            HotZoneViewport(360f, 800f, 3f),
            HotZoneViewport(800f, 600f, 2f),
            HotZoneViewport(720f, 720f, 2.5f)
        )
        val density = listOf(3f, 2f, 2.5f)
        viewports.forEachIndexed { i, viewport ->
            val scale = minOf(
                listOf(360f, 800f, 720f)[i] / 320f,
                listOf(800f, 600f, 720f)[i] / 200f
            )
            val offsetX = (listOf(360f, 800f, 720f)[i] - 320f * scale) / 2f
            val offsetY = (listOf(800f, 600f, 720f)[i] - 200f * scale) / 2f
            val p = viewport.screenPxToLogical(
                (offsetX + 123f * scale) * density[i],
                (offsetY + 77f * scale) * density[i]
            )
            assertNotNull(p)
            assertEquals(123f, p!!.x, 0.01f)
            assertEquals(77f, p.y, 0.01f)
        }
    }

    @Test fun matchesSameHotzoneOn1080p2kAndFoldableDisplays() {
        // Dimensions are real display pixels converted to dp by their respective density.
        val displays = listOf(
            Triple(1920f, 1080f, 3f),
            Triple(2560f, 1440f, 4f),
            Triple(2208f, 1840f, 3f)
        )
        for ((widthPx, heightPx, density) in displays) {
            val viewport = HotZoneViewport(widthPx / density, heightPx / density, density)
            val logical = LogicalHotPoint(120f, 180f)
            val scaleDp = minOf(widthPx / density / 320f, heightPx / density / 200f)
            val xPx = ((widthPx / density - 320f * scaleDp) / 2f + logical.x * scaleDp) * density
            val yPx = ((heightPx / density - 200f * scaleDp) / 2f + logical.y * scaleDp) * density
            val mapped = viewport.screenPxToLogical(xPx, yPx)
            assertNotNull(mapped)
            assertEquals(logical.x, mapped!!.x, 0.01f)
            assertEquals(logical.y, mapped.y, 0.01f)
        }
    }

    @Test fun rejectsLetterboxBars() {
        val viewport = HotZoneViewport(800f, 600f, 2f)
        assertNull(viewport.screenPxToLogical(800f, 10f))
    }

    @Test fun rejectsNonFiniteDimensionsAndTouchCoordinates() {
        assertThrows(IllegalArgumentException::class.java) {
            HotZoneViewport(Float.NaN, 600f, 2f)
        }
        assertThrows(IllegalArgumentException::class.java) {
            HotZoneViewport(800f, 600f, Float.POSITIVE_INFINITY)
        }
        val viewport = HotZoneViewport(800f, 600f, 2f)
        assertNull(viewport.screenPxToLogical(Float.NaN, 10f))
        assertNull(viewport.screenPxToLogical(10f, Float.POSITIVE_INFINITY))
    }
}
