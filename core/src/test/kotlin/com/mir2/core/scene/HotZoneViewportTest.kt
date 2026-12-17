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

    @Test fun rejectsLetterboxBars() {
        val viewport = HotZoneViewport(800f, 600f, 2f)
        assertNull(viewport.screenPxToLogical(10f, 300f))
    }
}
