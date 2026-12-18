package com.mir2.res

import org.junit.Assert.assertEquals
import org.junit.Assert.assertArrayEquals
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile

class WilTest {
    @Test
    fun opensClassicWILWIXPairWithVersionWord() {
        verifyPair(btVersion = 0)
    }

    @Test
    fun opensClassicWILWIXPairWithoutSeparateVersionWord() {
        verifyPair(btVersion = 1)
    }

    private fun verifyPair(btVersion: Int) {
        val dir = createTempDir(prefix = "mir2-wil-test")
        try {
            val wil = File(dir, "Prguse.wil")
            val wix = File(dir, "Prguse.wix")
            val paletteStart = if (btVersion == 0) 57 else 53
            val frameOffset = paletteStart + 1024
            RandomAccessFile(wil, "rw").use { raf ->
                raf.write("WMAGC".toByteArray(Charsets.ISO_8859_1))
                raf.write(ByteArray(36))
                writeIntLE(raf, 1) // image count
                writeIntLE(raf, 256) // palette colors
                writeIntLE(raf, 1024) // palette bytes
                if (btVersion == 0) writeIntLE(raf, 1) // explicit version field; version 1 rewinds into this slot
                val palette = ByteArray(1024)
                palette[6] = 0x33
                palette[5] = 0x22
                palette[4] = 0x11
                raf.write(palette)
                assertEquals(frameOffset.toLong(), raf.filePointer)
                writeShortLE(raf, 2) // width
                writeShortLE(raf, 1) // height
                writeShortLE(raf, -3) // hot X
                writeShortLE(raf, 4) // hot Y
                if (btVersion == 0) writeIntLE(raf, 0)
                raf.write(byteArrayOf(1, 1, 0, 0))
            }
            RandomAccessFile(wix, "rw").use { raf ->
                raf.write("WIMAG".toByteArray(Charsets.ISO_8859_1))
                raf.write(ByteArray(36))
                writeIntLE(raf, 1)
                if (btVersion == 0) writeIntLE(raf, 1)
                writeIntLE(raf, frameOffset)
            }
            val library = Wil.open(wil, wix)
            assertEquals(1, library.imageCount)
            assertEquals(256, library.colorCount)
            assertEquals(btVersion, library.btVersion)
            assertArrayEquals(intArrayOf(frameOffset), library.offsets)
            val meta = Wil.frameMeta(library, 0)
            assertEquals(2, meta!!.width)
            assertEquals(1, meta.height)
            assertEquals(-3, meta.hotX)
            assertEquals(4, meta.hotY)
        } finally {
            dir.deleteRecursively()
        }
    }

    private fun writeShortLE(raf: RandomAccessFile, value: Int) {
        raf.write(value and 0xff)
        raf.write((value ushr 8) and 0xff)
    }

    private fun writeIntLE(raf: RandomAccessFile, value: Int) {
        raf.write(value and 0xff)
        raf.write((value ushr 8) and 0xff)
        raf.write((value ushr 16) and 0xff)
        raf.write((value ushr 24) and 0xff)
    }
}
