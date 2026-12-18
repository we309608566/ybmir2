package com.mir2.res

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MapWalkabilityTest {
    @Test
    fun rejectsBackgroundForegroundAndClosedDoorFlags() {
        val map = MapData(
            5, 1, arrayOf(
                SmTile(0x8000, 0, 0, 0, 0, 0, 0, 0, 0),
                SmTile(0, 0, 0x8000, 0, 0, 0, 0, 0, 0),
                SmTile(0, 0, 0, 0x80, 0, 0, 0, 0, 0),
                SmTile(0, 0, 0, 0x80, 0x80, 0, 0, 0, 0),
                SmTile(0, 0, 0, 0, 0, 0, 0, 0, 0)
            )
        )
        assertFalse(map.isWalkable(0, 0))
        assertFalse(map.isWalkable(1, 0))
        assertTrue(map.isWalkable(2, 0)) // Door metadata is separate from terrain.
        assertFalse(map.isDoorPassable(2, 0))
        assertFalse(map.isDoorPassable(3, 0)) // Within one tile of the closed door.
        assertTrue(map.isDoorPassable(4, 0)) // Outside the closed-door radius.
        assertFalse(map.isPassable(2, 0))
        assertFalse(map.isPassable(3, 0))
        assertTrue(map.isPassable(4, 0))
        assertFalse(map.isWalkable(-1, 0))
    }
    @Test
    fun traversalRejectsClosedDoorCellsAndBlockedIntermediateTiles() {
        val map = MapData(
            3, 1, arrayOf(
                SmTile(0, 0, 0, 0, 0, 0, 0, 0, 0),
                SmTile(0, 0, 0, 0x80, 0, 0, 0, 0, 0),
                SmTile(0, 0, 0, 0, 0, 0, 0, 0, 0)
            )
        )
        assertFalse(map.canTraverse(0, 0, 2, 0))
        assertTrue(map.canTraverse(0, 0, 0, 0))
        val doorCell = MapData(3, 1, arrayOf(
            SmTile(0, 0, 0, 0, 0, 0, 0, 0, 0),
            SmTile(0, 0, 0, 0x80, 0, 0, 0, 0, 0),
            SmTile(0, 0, 0, 0, 0, 0, 0, 0, 0)
        ))
        assertFalse(doorCell.canTraverse(0, 0, 1, 0))
    }

}
