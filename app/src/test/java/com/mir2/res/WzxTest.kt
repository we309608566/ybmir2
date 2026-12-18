package com.mir2.res

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile

class WzxTest {
    @Test
    fun readsFormatWordAtOffsetFortyAndFrameCountAtOffsetFortyFour() {
        val file = File.createTempFile("mir2-index", ".wzx")
        try {
            RandomAccessFile(file, "rw").use { raf ->
                raf.write(ByteArray(40))
                writeU32(raf, 0x12345678)
                writeU32(raf, 2)
                writeU32(raf, 64)
                writeU32(raf, 128)
            }
            val index = Wzx.read(file)
            assertEquals(0x12345678, index.versionFlag)
            assertEquals(2, index.size)
            assertArrayEquals(intArrayOf(64, 128), index.offsets)
        } finally {
            file.delete()
        }
    }

    private fun writeU32(raf: RandomAccessFile, value: Int) {
        raf.write(value and 0xff)
        raf.write((value ushr 8) and 0xff)
        raf.write((value ushr 16) and 0xff)
        raf.write((value ushr 24) and 0xff)
    }
}
