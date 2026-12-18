package com.mir2.res

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MapWalkabilityTest {
    @Test
    fun rejectsBackgroundForegroundAndClosedDoorFlags() {
        val map = MapData(
            4, 1, arrayOf(
                SmTile(0x8000, 0, 0, 0, 0, 0, 0, 0, 0),
                SmTile(0, 0, 0x8000, 0, 0, 0, 0, 0, 0),
                SmTile(0, 0, 0, 0x80, 0, 0, 0, 0, 0),
                SmTile(0, 0, 0, 0x80, 0x80, 0, 0, 0, 0)
            )
        )
        assertFalse(map.isWalkable(0, 0))
        assertFalse(map.isWalkable(1, 0))
        assertFalse(map.isWalkable(2, 0))
        assertTrue(map.isWalkable(3, 0))
        assertFalse(map.isWalkable(-1, 0))
    }
}
