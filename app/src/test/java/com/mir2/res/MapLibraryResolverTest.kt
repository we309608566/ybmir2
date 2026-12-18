package com.mir2.res

import org.junit.Assert.assertEquals
import org.junit.Test

class MapLibraryResolverTest {
    @Test
    fun resolvesBaseAndNumberedObjectAreas() {
        assertEquals("Objects", MapLibraryResolver.objects(0))
        assertEquals("Objects2", MapLibraryResolver.objects(1))
        assertEquals("Objects3", MapLibraryResolver.objects(2))
        assertEquals("Objects256", MapLibraryResolver.objects(255 - 1))
    }

    @Test
    fun resolvesAllThreeMapLayers() {
        assertEquals("Tiles", MapLibraryResolver.forLayer(0, 9))
        assertEquals("SmTiles", MapLibraryResolver.forLayer(1, 9))
        assertEquals("Objects4", MapLibraryResolver.forLayer(2, 3))
    }
}
