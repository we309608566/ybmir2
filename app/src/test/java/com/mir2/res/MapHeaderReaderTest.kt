package com.mir2.res

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile

class MapHeaderReaderTest {
    @Test
    fun mapCellsSeparateTerrainBlockingFromDoorPassability() {
        val map = MapData(
            5, 1,
            arrayOf(
                SmTile(0x8000, 0, 0, 0, 0, 0, 0, 0, 0),
                SmTile(0, 0, 0x8000, 0, 0, 0, 0, 0, 0),
                SmTile(0, 0, 0, 0x80, 0, 0, 0, 0, 0),
                SmTile(0, 0, 0, 0x80, 0x80, 0, 0, 0, 0),
                SmTile(0, 0, 0, 0, 0, 0, 0, 0, 0)
            )
        )
        assertEquals(false, map.isWalkable(0, 0))
        assertEquals(false, map.isWalkable(1, 0))
        assertEquals(true, map.isWalkable(2, 0))
        assertEquals(true, map.isWalkable(3, 0))
        assertEquals(false, map.isDoorPassable(2, 0))
        assertEquals(false, map.isDoorPassable(3, 0))
        assertEquals(true, map.isDoorPassable(4, 0))
        assertEquals(false, map.isPassable(2, 0))
        assertEquals(false, map.isPassable(3, 0))
        assertEquals(true, map.isPassable(4, 0))
    }

    @Test
    fun pathTraversalRejectsBlockedIntermediateTilesAndDiagonalCornerCuts() {
        val map = MapData(
            3, 3,
            Array(9) { index ->
                if (index == 1) SmTile(0x8000, 0, 0, 0, 0, 0, 0, 0, 0)
                else SmTile(0, 0, 0, 0, 0, 0, 0, 0, 0)
            }
        )
        assertEquals(false, map.canTraverse(0, 0, 2, 0))
        assertEquals(false, map.canTraverse(0, 0, 1, 1))
        assertEquals(true, map.canTraverse(0, 0, 0, 1))
        assertEquals(false, map.canTraverse(0, 0, 3, 0))
    }

    @Test
    fun readsWidthAndHeightFromFirstTwoLittleEndianWords() {
        val file = File.createTempFile("mir2-header", ".map")
        try {
            RandomAccessFile(file, "rw").use { raf ->
                raf.write(byteArrayOf(0x34, 0x02, 0x78, 0x01))
                raf.write(ByteArray(48))
            }
            val header = MapHeaderReader.read(file)
            assertEquals(0x0234, header.width)
            assertEquals(0x0178, header.height)
            assertEquals(52, header.raw.size)
        } finally {
            file.delete()
        }
    }
}
