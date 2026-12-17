package com.mir2.server

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile

class CollisionMapTest {
    @Test
    fun readsTenByteCellsAndPassabilityFlag() {
        val file = File.createTempFile("mir2-collision", ".map")
        try {
            RandomAccessFile(file, "rw").use { raf ->
                raf.write(byteArrayOf(2, 0, 2, 0))
                raf.write(ByteArray(48))
                repeat(4) { index ->
                    raf.write(ByteArray(7))
                    raf.write(if (index == 1) 0 else 1)
                    raf.write(byteArrayOf(0, 0))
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
