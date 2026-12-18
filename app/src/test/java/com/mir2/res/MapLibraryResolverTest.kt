package com.mir2.res

import org.junit.Assert.assertEquals
import org.junit.Test

class MapLibraryResolverTest {
    @Test
    fun resolvesBaseAndNumberedObjectAreas() {
        assertEquals("Objects", MapLibraryResolver.objects(0))
        assertEquals("Objects2", MapLibraryResolver.objects(1))
        assertEquals("Objects3", MapLibraryResolver.objects(2))
        assertEquals("Objects256", MapLibraryResolver.objects(255))
    }

    @Test
    fun resolvesAllThreeMapLayers() {
        assertEquals("Tiles", MapLibraryResolver.forLayer(0, 9))
        assertEquals("SmTiles", MapLibraryResolver.forLayer(1, 9))
        assertEquals("Objects4", MapLibraryResolver.forLayer(2, 3))
    }
    @Test
    fun preloadsEveryAnimatedForegroundFrameAfterDoorOffset() {
        val tile = SmTile(
            background = 0, middle = 0, foreground = 100,
            doorIndex = 0x81, doorOffset = 0x82,
            animationFrame = 3, animationTick = 1, area = 0, light = 0
        )
        assertEquals(listOf(101, 102, 103), MapLibraryResolver.foregroundFrameIds(tile).toList())
    }

    @Test
    fun rendererFrameSelectionUsesTheSameAnimatedDoorSequence() {
        val tile = SmTile(
            background = 0, middle = 0, foreground = 100,
            doorIndex = 0x81, doorOffset = 0x82,
            animationFrame = 3, animationTick = 1, area = 0, light = 0
        )
        assertEquals(101, MapLibraryResolver.foregroundFrameId(tile, 0))
        assertEquals(102, MapLibraryResolver.foregroundFrameId(tile, 2))
        assertEquals(103, MapLibraryResolver.foregroundFrameId(tile, 4))
        assertEquals(101, MapLibraryResolver.foregroundFrameId(tile, 6))
    }

    @Test
    fun ignoresDoorOffsetWhenDoorIsNotActive() {
        val tile = SmTile(
            background = 0, middle = 0, foreground = 100,
            doorIndex = 0x80, doorOffset = 0x82,
            animationFrame = 0, animationTick = 1, area = 0, light = 0
        )
        assertEquals(listOf(99), MapLibraryResolver.foregroundFrameIds(tile).toList())
        assertEquals(99, MapLibraryResolver.foregroundFrameId(tile, 0))
    }

}
