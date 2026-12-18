package com.mir2.res

import java.io.File
import java.io.RandomAccessFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WilFrameMetaTest {
    private fun library(width: Int, height: Int, hotX: Int, hotY: Int, offset: Int = 8): WilLibrary {
        val file = File.createTempFile("mir2-frame-meta", ".wil")
        file.deleteOnExit()
        RandomAccessFile(file, "rw").use { raf ->
            if (offset > 0) raf.write(ByteArray(offset))
            raf.writeShortLE(width)
            raf.writeShortLE(height)
            raf.writeShortLE(hotX)
            raf.writeShortLE(hotY)
        }
        return WilLibrary(
            file = file,
            indexFile = file,
            title = "test",
            imageCount = 1,
            colorCount = 256,
            btVersion = 1,
            palette = IntArray(256),
            offsets = intArrayOf(offset),
            dataStart = 0L
        )
    }

    @Test
    fun readsFrameDimensionsAndSignedHotspots() {
        val meta = Wil.frameMeta(library(64, 80, -12, 23), 0)
        assertEquals(64, meta?.width)
        assertEquals(80, meta?.height)
        assertEquals(-12, meta?.hotX)
        assertEquals(23, meta?.hotY)
    }

    @Test
    fun rejectsInvalidDimensionsAndMissingOffsets() {
        assertNull(Wil.frameMeta(library(0, 80, 0, 0), 0))
        assertNull(Wil.frameMeta(library(64, 80, 0, 0, offset = 0), 0))
        assertNull(Wil.frameMeta(library(64, 80, 0, 0), 1))
    }

    private fun RandomAccessFile.writeShortLE(value: Int) {
        write(value and 0xff)
        write((value ushr 8) and 0xff)
    }
}
