package com.mir2.res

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

    private fun mapOf(tile: SmTile) = MapData(1, 1, arrayOf(tile))
}
