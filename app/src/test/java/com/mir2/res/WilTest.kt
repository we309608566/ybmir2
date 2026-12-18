package com.mir2.res

import org.junit.Assert.assertEquals
import org.junit.Assert.assertArrayEquals
import org.junit.Test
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

    @Test
    fun opensILIBAndINDXVariantWithFixedHeaderOffsets() {
        val dir = createTempDir(prefix = "mir2-ilib-test")
        try {
            val wil = File(dir, "ChrSel.wil")
            val wix = File(dir, "ChrSel.wix")
            val frameOffset = 56 + 1024
            RandomAccessFile(wil, "rw").use { raf ->
                raf.write("#ILIB".toByteArray(Charsets.ISO_8859_1))
                raf.write(ByteArray(35))
                writeIntLE(raf, 0) // btVersion 0
                writeIntLE(raf, 1)
                writeIntLE(raf, 256)
                writeIntLE(raf, 1024)
                raf.write(ByteArray(1024))
                writeShortLE(raf, 3)
                writeShortLE(raf, 2)
                writeShortLE(raf, 7)
                writeShortLE(raf, -5)
                writeIntLE(raf, 0)
                raf.write(ByteArray(16))
            }
            RandomAccessFile(wix, "rw").use { raf ->
                raf.write("#INDX".toByteArray(Charsets.ISO_8859_1))
                raf.write(ByteArray(39))
                writeIntLE(raf, 1)
                writeIntLE(raf, frameOffset)
            }
            val library = Wil.open(wil, wix)
            assertEquals("#ILIB", library.title)
            assertEquals(0, library.btVersion)
            assertArrayEquals(intArrayOf(frameOffset), library.offsets)
            val meta = Wil.frameMeta(library, 0)!!
            assertEquals(3, meta.width)
            assertEquals(2, meta.height)
            assertEquals(7, meta.hotX)
            assertEquals(-5, meta.hotY)
        } finally {
            dir.deleteRecursively()
        }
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

    @Test
    fun decodesIndexedPalettePixelsAndFlipsBottomUpRows() {
        val palette = IntArray(256)
        palette[1] = 0xff110001.toInt()
        palette[2] = 0xff220002.toInt()
        palette[3] = 0xff330003.toInt()
        palette[4] = 0xff440004.toInt()
        val library = WilLibrary(File("test.wil"), File("test.wix"), "test", 1, 256, 1,
            palette, intArrayOf(1), 0L)
        val pixels = Wil.decodePixels(library, 2, 2, byteArrayOf(3, 4, 0, 0, 1, 2, 0, 0))
        assertArrayEquals(intArrayOf(palette[1], palette[2], palette[3], palette[4]), pixels)
    }

    @Test
    fun decodesRgb565PixelsAndKeepsZeroTransparent() {
        val library = WilLibrary(File("test.wil"), File("test.wix"), "test", 1, 65536, 1,
            IntArray(256), intArrayOf(1), 0L)
        val raw = byteArrayOf(0x1f, 0x00, 0x00, 0x00, 0x00, 0xf8.toByte(), 0xe0.toByte(), 0x07)
        val pixels = Wil.decodePixels(library, 2, 2, raw)
        assertEquals(0xffff0000.toInt(), pixels[0])
        assertEquals(0xff00ff00.toInt(), pixels[1])
        assertEquals(0xff0000ff.toInt(), pixels[2])
        assertEquals(0, pixels[3])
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
