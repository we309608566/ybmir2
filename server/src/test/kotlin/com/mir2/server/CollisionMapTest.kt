package com.mir2.server

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile

class CollisionMapTest {
    @Test
    fun readsColumnMajorTwelveByteCellsAndClosedDoorFlags() {
        val file = File.createTempFile("mir2-collision", ".map")
        try {
            RandomAccessFile(file, "rw").use { raf ->
                raf.write(byteArrayOf(2, 0, 2, 0))
                raf.write(ByteArray(48))
                repeat(4) { index ->
                    raf.write(ByteArray(6))
                    raf.write(0x80) // door present
                    raf.write(if (index == 2) 0 else 0x80) // one closed door, others open
                    raf.write(byteArrayOf(0, 0, 0, 0))
                }
            }
            val map = CollisionMap.load(file)!!
            assertTrue(map.isWalkable(0, 0))
            assertFalse(map.isWalkable(1, 0))
            assertFalse(map.isWalkable(-1, 0))
            assertFalse(map.isWalkable(2, 2))
        } finally { file.delete() }
    }
}
