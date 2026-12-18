package com.mir2.res

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MapCollisionTest {
    @Test
    fun foregroundHighBitDoesNotBlockOrdinaryWalking() {
        val map = mapOf(SmTile(0, 0, 0x8001, 0, 0, 0, 0, 0, 0))
        assertTrue(map.isWalkable(0, 0))
        assertTrue(map.isPassable(0, 0))
    }

    @Test
    fun backgroundHighBitBlocksOrdinaryWalking() {
        val map = mapOf(SmTile(0x8001, 0, 0, 0, 0, 0, 0, 0, 0))
        assertFalse(map.isWalkable(0, 0))
        assertFalse(map.isPassable(0, 0))
    }

    @Test
    fun closedDoorBlocksAndOpenDoorAllowsMovement() {
        val closed = mapOf(SmTile(0, 0, 0, 0x81, 0, 0, 0, 0, 0))
        val open = mapOf(SmTile(0, 0, 0, 0x81, 0x80, 0, 0, 0, 0))
        assertFalse(closed.isPassable(0, 0))
        assertTrue(open.isPassable(0, 0))
    }


    @Test
    fun diagonalMovementCannotCutAcrossBlockedCorner() {
        val tiles = Array(9) { SmTile(0, 0, 0, 0, 0, 0, 0, 0, 0) }
        tiles[1 * 3 + 0] = SmTile(0x8001, 0, 0, 0, 0, 0, 0, 0, 0)
        val map = MapData(3, 3, tiles)
        assertFalse(map.canTraverse(0, 0, 1, 1))
    }

    @Test
    fun traversalRejectsOutOfBoundsAndBlockedIntermediateCells() {
        val tiles = Array(4) { SmTile(0, 0, 0, 0, 0, 0, 0, 0, 0) }
        tiles[1] = SmTile(0x8001, 0, 0, 0, 0, 0, 0, 0, 0)
        val map = MapData(4, 1, tiles)
        assertFalse(map.canTraverse(0, 0, 4, 0))
        assertFalse(map.canTraverse(0, 0, 3, 0))
        assertTrue(map.canTraverse(2, 0, 3, 0))
    }


    @Test
    fun blockedDiagonalSlidesAlongOpenAxis() {
        val tiles = Array(9) { SmTile(0, 0, 0, 0, 0, 0, 0, 0, 0) }
        tiles[1] = SmTile(0x8001, 0, 0, 0, 0, 0, 0, 0, 0)
        val map = MapData(3, 3, tiles)
        val result = map.resolveMovement(0.5f, 0.5f, 1.5f, 1.5f)
        assertTrue(result.x < 1f)
        assertEquals(1.5f, result.y, 0.001f)
    }

    @Test
    fun blockedSpawnCellAllowsLeavingButNotMovementWithinTheCell() {
        val tiles = arrayOf(
            SmTile(0x8001, 0, 0, 0, 0, 0, 0, 0, 0),
            SmTile(0, 0, 0, 0, 0, 0, 0, 0, 0)
        )
        val map = MapData(2, 1, tiles)
        assertFalse(map.canTraverse(0, 0, 0, 0))
        assertTrue(map.canTraverse(0, 0, 1, 0))
        val stayed = map.resolveMovement(0.1f, 0f, 0.8f, 0f)
        assertEquals(0.1f, stayed.x, 0.001f)
        val escaped = map.resolveMovement(0.1f, 0f, 1.1f, 0f)
        assertEquals(1f, escaped.x, 0.001f)
    }

    @Test
    fun nonFiniteMovementCoordinatesCannotPoisonWorldPosition() {
        val map = MapData(3, 3, Array(9) { SmTile(0, 0, 0, 0, 0, 0, 0, 0, 0) })
        assertEquals(MapPosition(1f, 2f), map.resolveMovement(1f, 2f, Float.NaN, 1f))
        assertEquals(MapPosition(1f, 2f), map.resolveMovement(1f, 2f, 1f, Float.POSITIVE_INFINITY))
        assertEquals(MapPosition(0f, 2f), map.resolveMovement(Float.NaN, 2f, 1f, 1f))
    }

    @Test
    fun resolvedMovementRemainsInsideMapBounds() {
        val map = MapData(2, 2, Array(4) { SmTile(0, 0, 0, 0, 0, 0, 0, 0, 0) })
        val result = map.resolveMovement(0.5f, 0.5f, 5f, -2f)
        assertEquals(1f, result.x, 0.001f)
        assertEquals(0f, result.y, 0.001f)
    }

    private fun mapOf(tile: SmTile) = MapData(1, 1, arrayOf(tile))
}
