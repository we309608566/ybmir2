package com.mir2.res

import org.junit.Assert.assertEquals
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
        assertTrue(map.isWalkable(1, 0))
        assertTrue(map.isWalkable(2, 0)) // Door metadata is separate from terrain.
        assertFalse(map.isDoorPassable(2, 0))
        assertTrue(map.isDoorPassable(3, 0)) // Open door cell.
        assertFalse(map.isPassable(2, 0))
        assertTrue(map.isPassable(3, 0))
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


class NearestPassableTest {
    @Test
    fun findsNearestOpenCellAroundBlockedSpawn() {
        val blocked = SmTile(0x8000, 0, 0, 0, 0, 0, 0, 0, 0)
        val open = SmTile(0, 0, 0, 0, 0, 0, 0, 0, 0)
        val map = MapData(3, 3, arrayOf(
            blocked, blocked, blocked,
            blocked, blocked, blocked,
            blocked, blocked, open
        ))
        assertEquals(MapPosition(2f, 2f), map.nearestPassable(1, 1, 2))
    }

    @Test
    fun returnsNullWhenNoPassableCellWithinRadius() {
        val blocked = SmTile(0x8000, 0, 0, 0, 0, 0, 0, 0, 0)
        val map = MapData(3, 3, Array(9) { blocked })
        assertEquals(null, map.nearestPassable(1, 1, 2))
    }

    @Test
    fun treatsClosedDoorsAsBlockedSpawnCells() {
        val closedDoor = SmTile(0, 0, 0, 0x80, 0, 0, 0, 0, 0)
        val open = SmTile(0, 0, 0, 0, 0, 0, 0, 0, 0)
        val map = MapData(2, 1, arrayOf(closedDoor, open))
        assertEquals(MapPosition(1f, 0f), map.nearestPassable(0, 0, 1))
    }

    @Test
    fun rejectsCoordinatesOutsideMapInsteadOfClampingToEdge() {
        val open = SmTile(0, 0, 0, 0, 0, 0, 0, 0, 0)
        val map = MapData(2, 2, Array(4) { open })
        assertEquals(null, map.nearestPassable(-1, 0, 1))
        assertEquals(null, map.nearestPassable(2, 1, 1))
        assertEquals(null, map.nearestPassable(0, -1, 1))
        assertEquals(null, map.nearestPassable(0, 2, 1))
    }
}
