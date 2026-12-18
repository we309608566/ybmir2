package com.mir2.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ViewportTransformTest {
    @Test
    fun mapsSceneCenterToScreenCenterOnWideDisplay() {
        val transform = ViewportTransform.create(800, 360)!!
        val (x, y) = transform.toScene(400f, 180f)
        assertEquals(480f, x, 0.001f)
        assertEquals(270f, y, 0.001f)
    }

    @Test
    fun mapsSceneCenterToScreenCenterOnPortraitDisplay() {
        val transform = ViewportTransform.create(360, 800)!!
        val (x, y) = transform.toScene(180f, 400f)
        assertEquals(480f, x, 0.001f)
        assertEquals(270f, y, 0.001f)
    }

    @Test
    fun roundTripsSceneCornersWithoutCoordinateDrift() {
        val transform = ViewportTransform.create(800, 360)!!
        val leftTop = screenPointForScene(transform, 0f, 0f)
        val rightBottom = screenPointForScene(transform, 960f, 540f)
        assertEquals(0f, transform.toScene(leftTop.first, leftTop.second).first, 0.001f)
        assertEquals(0f, transform.toScene(leftTop.first, leftTop.second).second, 0.001f)
        assertEquals(960f, transform.toScene(rightBottom.first, rightBottom.second).first, 0.001f)
        assertEquals(540f, transform.toScene(rightBottom.first, rightBottom.second).second, 0.001f)
    }

    @Test
    fun rejectsTouchesInLetterboxOutsideAuthoredScene() {
        val wide = ViewportTransform.create(800, 360)!!
        // The 1024x600 viewport is centered vertically in a 16:9 surface;
        // the extra top and bottom bands are not part of the scene.
        assertEquals(false, wide.containsScenePoint(400f, 0f))
        assertEquals(true, wide.containsScenePoint(400f, 180f))

        val portrait = ViewportTransform.create(360, 800)!!
        // Portrait uses the full width but has top/bottom letterboxing around
        // the centered scene inside the logical viewport.
        assertEquals(false, portrait.containsScenePoint(180f, 294.5f))
        assertEquals(true, portrait.containsScenePoint(180f, 400f))
    }

    @Test
    fun rejectsInvalidSurfaceDimensions() {
        assertNull(ViewportTransform.create(0, 360))
        assertNull(ViewportTransform.create(800, 0))
    }

    private fun screenPointForScene(transform: ViewportTransform, x: Float, y: Float): Pair<Float, Float> {
        val viewportX = transform.sceneOffsetX + x * transform.sceneScale
        val viewportY = transform.sceneOffsetY + y * transform.sceneScale
        return (transform.viewportOffsetX + viewportX * transform.viewportScale) to
            (transform.viewportOffsetY + viewportY * transform.viewportScale)
    }
}
