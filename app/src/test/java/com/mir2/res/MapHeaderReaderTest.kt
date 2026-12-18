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
