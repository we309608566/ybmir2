package com.mir2.server

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile

class CollisionMapTest {
    @Test
    fun blocksCellsMarkedByOriginalBackgroundAndForegroundHighBits() {
        val file = File.createTempFile("mir2-map-flags", ".map")
        try {
            RandomAccessFile(file, "rw").use { raf ->
                raf.write(byteArrayOf(2, 0, 2, 0))
                raf.write(ByteArray(48))
                repeat(4) { index ->
                    val cell = ByteArray(12)
                    when (index) {
                        0 -> cell[1] = 0x80.toByte() // wBkImg $8000
                        1 -> cell[5] = 0x80.toByte() // wFrImg $8000
                    }
                    raf.write(cell)
                }
            }
            val map = CollisionMap.load(file)!!
            assertFalse(map.isWalkable(0, 0))
            assertFalse(map.isWalkable(0, 1))
            assertTrue(map.isWalkable(1, 0))
            assertTrue(map.isWalkable(1, 1))
        } finally { file.delete() }
    }

    @Test
    fun keepsTerrainAndDoorChecksSeparateAndUsesCellLocalDoorState() {
        val file = File.createTempFile("mir2-collision", ".map")
        try {
            RandomAccessFile(file, "rw").use { raf ->
                raf.write(byteArrayOf(4, 0, 4, 0))
                raf.write(ByteArray(48))
                repeat(16) { index ->
                    val cell = ByteArray(12)
                    if (index == 5) {
                        cell[6] = 0x80.toByte() // closed door at (1,1)
                        cell[7] = 0
                    }
                    if (index == 15) {
                        cell[6] = 0x80.toByte() // open door at (3,3)
                        cell[7] = 0x80.toByte()
                    }
                    raf.write(cell)
                }
            }
            val map = CollisionMap.load(file)!!
            assertTrue(map.isWalkable(1, 1)) // CanWalk terrain flag is clear
            assertFalse(map.isDoorPassable(1, 1))
            assertTrue(map.isDoorPassable(2, 2)) // ordinary cell-local door test
            assertFalse(map.isDoorAreaOpen(2, 2)) // ArroundDoorOpened excludes the surrounding 3x3
            assertTrue(map.isDoorAreaOpen(3, 3)) // open door does not block its area
            assertTrue(map.isDoorPassable(3, 3)) // open door does not block
            assertTrue(map.isDoorPassable(3, 2))
            assertFalse(map.isWalkable(-1, 0))
            assertFalse(map.isPassable(1, 1))
        } finally { file.delete() }
    }
}
