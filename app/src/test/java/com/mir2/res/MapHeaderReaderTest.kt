package com.mir2.res

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile

class MapHeaderReaderTest {
    @Test
    fun readsWidthAndHeightFromFirstTwoLittleEndianWords() {
        val file = File.createTempFile("mir2-header", ".map")
        try {
            RandomAccessFile(file, "rw").use { raf ->
                raf.write(byteArrayOf(0x34, 0x12, 0x78, 0x56))
                raf.write(ByteArray(48))
            }
            val header = MapHeaderReader.read(file)
            assertEquals(0x1234, header.width)
            assertEquals(0x5678, header.height)
            assertEquals(52, header.raw.size)
        } finally {
            file.delete()
        }
    }
}
