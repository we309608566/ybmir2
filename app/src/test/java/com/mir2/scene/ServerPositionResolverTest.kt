package com.mir2.scene

import com.mir2.res.MapData
import com.mir2.res.SmTile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ServerPositionResolverTest {
    @Test
    fun acceptsExactPassableServerCell() {
        val map = openMap()
        assertEquals(1f to 0f, authoritativeServerPosition(map, 1, 0)?.let { it.x to it.y })
    }

    @Test
    fun rejectsBlockedServerCellInsteadOfRelocatingToNeighbor() {
        val tiles = arrayOf(
            SmTile(0, 0, 0, 0, 0, 0, 0, 0, 0),
            SmTile(0x8001, 0, 0, 0, 0, 0, 0, 0, 0)
        )
        val map = MapData(2, 1, tiles)
        assertNull(authoritativeServerPosition(map, 1, 0))
    }

    @Test
    fun rejectsOutOfBoundsServerCell() {
        assertNull(authoritativeServerPosition(openMap(), 2, 0))
    }

    @Test
    fun validatesCoordinatesWhenMapIsNotLoadedYet() {
        assertEquals(255f to 255f, authoritativeServerPosition(null, 255, 255)?.let { it.x to it.y })
        assertNull(authoritativeServerPosition(null, 256, 255))
        assertNull(authoritativeServerPosition(null, -1, 0))
    }

    private fun openMap() = MapData(
        2, 1, Array(2) { SmTile(0, 0, 0, 0, 0, 0, 0, 0, 0) }
    )
}
