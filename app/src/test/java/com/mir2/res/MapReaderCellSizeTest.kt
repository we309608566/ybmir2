package com.mir2.res

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile

class MapReaderCellSizeTest {
    @Test
    fun readsExtendedMapCellLayoutsWithoutLosingColumnAlignment() {
        for (cellBytes in listOf(12, 14, 20)) {
            val file = File.createTempFile("mir2-map-$cellBytes", ".map")
            try {
                RandomAccessFile(file, "rw").use { raf ->
                    raf.write(ByteArray(52))
                    writeCell(raf, 0x0011, 0x0022, 0x0033, cellBytes)
                    writeCell(raf, 0x0044, 0x0055, 0x0066, cellBytes)
                }
                val map = MapReader.readTiles(file, width = 2, height = 1, headerBytes = 52L)
                assertEquals(cellBytes, map.cellBytes)
                assertEquals(0x0011, map.tile(0, 0)!!.background)
                assertEquals(0x0022, map.tile(0, 0)!!.middle)
                assertEquals(0x0033, map.tile(0, 0)!!.foreground)
                assertEquals(0x0044, map.tile(1, 0)!!.background)
                assertEquals(0x0055, map.tile(1, 0)!!.middle)
                assertEquals(0x0066, map.tile(1, 0)!!.foreground)
            } finally {
                file.delete()
            }
        }
    }

    private fun writeCell(raf: RandomAccessFile, back: Int, middle: Int, front: Int, cellBytes: Int) {
        writeShortLE(raf, back)
        writeShortLE(raf, middle)
        writeShortLE(raf, front)
        raf.write(byteArrayOf(0, 0, 0, 0, 0, 0))
        repeat(cellBytes - 12) { raf.write(0x7f) }
    }

    private fun writeShortLE(raf: RandomAccessFile, value: Int) {
        raf.write(value and 0xff)
        raf.write((value ushr 8) and 0xff)
    }
}
