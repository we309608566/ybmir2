package com.mir2.scene

import org.junit.Assert.assertEquals
import org.junit.Test

class MapSceneRendererBoundsTest {
    @Test
    fun preloadBoundsFollowClampedCameraAtTopLeftMapEdge() {
        val (cameraX, cameraY) = MapRenderGeometry.cameraCenter(
            mapWidth = 100,
            mapHeight = 100,
            playerX = 0f,
            playerY = 0f
        )
        assertEquals(10f, cameraX, 0.001f)
        assertEquals(8.4375f, cameraY, 0.001f)

        val bounds = MapRenderGeometry.foregroundScanBounds(100, 100, cameraX, cameraY)
        assertEquals(0, bounds.startX)
        assertEquals(26, bounds.endX)
        assertEquals(0, bounds.startY)
        assertEquals(19, bounds.endY)
    }

    @Test
    fun preloadBoundsUseMapCenterWhenMapIsSmallerThanViewport() {
        val (cameraX, cameraY) = MapRenderGeometry.cameraCenter(
            mapWidth = 10,
            mapHeight = 8,
            playerX = 0f,
            playerY = 0f
        )
        assertEquals(4.5f, cameraX, 0.001f)
        assertEquals(3.5f, cameraY, 0.001f)
        val bounds = MapRenderGeometry.foregroundScanBounds(10, 8, cameraX, cameraY)
        assertEquals(0, bounds.startX)
        assertEquals(9, bounds.endX)
        assertEquals(0, bounds.startY)
        assertEquals(7, bounds.endY)
    }
    @Test
    fun backgroundPreloadBoundsMatchRendererTwoByTwoAlignment() {
        val foreground = MapScanBounds(startX = 3, endX = 18, startY = 5, endY = 20)
        val background = MapRenderGeometry.backgroundScanBounds(30, 30, foreground)
        assertEquals(2, background.startX)
        assertEquals(18, background.endX)
        assertEquals(4, background.startY)
        assertEquals(20, background.endY)
    }

    @Test
    fun backgroundPreloadBoundsStayInsideOddSizedMapEdges() {
        val foreground = MapScanBounds(startX = 0, endX = 9, startY = 0, endY = 7)
        val background = MapRenderGeometry.backgroundScanBounds(10, 8, foreground)
        assertEquals(0, background.startX)
        assertEquals(9, background.endX)
        assertEquals(0, background.startY)
        assertEquals(7, background.endY)
    }

    @Test
    fun cameraClampUsesRendererTileDimensions() {
        val (cameraX, cameraY) = MapRenderGeometry.cameraCenter(
            mapWidth = 80,
            mapHeight = 60,
            playerX = 0f,
            playerY = 0f,
            tileWidth = 60f,
            tileHeight = 40f
        )
        assertEquals(8f, cameraX, 0.001f)
        assertEquals(6.75f, cameraY, 0.001f)
    }

}
