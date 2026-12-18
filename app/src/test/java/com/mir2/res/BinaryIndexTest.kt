package com.mir2.res

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile

class BinaryIndexTest {
    @Test
    fun readsLegacyWixHeaderAndOffsets() {
        val file = File.createTempFile("mir2-index", ".wix")
        try {
            RandomAccessFile(file, "rw").use { raf ->
                raf.write(ByteArray(40) { if (it == 0) 'M'.code.toByte() else 0 })
                writeIntLE(raf, 2)
                writeIntLE(raf, 7)
                writeIntLE(raf, 52)
                writeIntLE(raf, 60)
                raf.write(ByteArray(8))
            }
            val index = Wix.read(file)
            assertEquals(2, index.size)
            assertEquals(7, index.versionFlag)
            assertEquals(52, index[0])
            assertEquals(60, index[1])
        } finally { file.delete() }
    }

    @Test
    fun readsWzxHeaderAndFrameOffsets() {
        val file = File.createTempFile("mir2-index", ".wzx")
        try {
            RandomAccessFile(file, "rw").use { raf ->
                raf.write(ByteArray(40) { if (it == 0) 'M'.code.toByte() else 0 })
                writeIntLE(raf, 0x004bc37c)
                writeIntLE(raf, 2)
                writeIntLE(raf, 16)
                writeIntLE(raf, 40)
            }
            val index = Wzx.read(file)
            assertEquals(2, index.size)
            assertEquals(0x004bc37c, index.versionFlag)
            assertEquals(16, index[0])
            assertEquals(40, index[1])
        } finally { file.delete() }
    }

    @Test
    fun readsWzlFrameHeadersUsingWzxOffsets() {
        val wzl = File.createTempFile("mir2-library", ".wzl")
        val wzx = File.createTempFile("mir2-library", ".wzx")
        try {
            RandomAccessFile(wzl, "rw").use { raf ->
                raf.seek(16)
                writeFrameHeader(raf, 2, 2, -3, 4, 1, 5)
                raf.write(0)
                raf.seek(40)
                writeFrameHeader(raf, 1, 1, 2, -1, 1, 6)
                raf.write(0)
            }
            RandomAccessFile(wzx, "rw").use { raf ->
                raf.write(ByteArray(40))
                writeIntLE(raf, 0)
                writeIntLE(raf, 2)
                writeIntLE(raf, 16)
                writeIntLE(raf, 40)
            }
            val library = Wzl.open(wzl, Wzx.read(wzx))
            assertEquals(2, library.entries.size)
            assertEquals(2, library.entries[0].header?.width)
            assertEquals(-3, library.entries[0].header?.offsetX)
            assertEquals(4, library.entries[0].header?.offsetY)
            assertEquals(1, library.entries[1].header?.width)
            assertTrue(library.entries[0].header?.is16Bit ?: false)
            assertEquals(5, library.entries[0].header?.pixelFormat)
            assertEquals(6, library.entries[1].header?.pixelFormat) // format 6 is BGR24 / packed-alpha RGB565
            assertEquals(8, library.entries[0].header?.payloadCapacity)
            assertEquals(1, library.entries[1].header?.payloadCapacity)
        } finally {
            wzl.delete()
            wzx.delete()
        }
    }

    private fun writeFrameHeader(raf: RandomAccessFile, width: Int, height: Int, x: Int, y: Int, compressedSize: Int, pixelFormat: Int = 4) {
        raf.write(pixelFormat)
        raf.write(byteArrayOf(0, 0, 0))
        writeShortLE(raf, width)
        writeShortLE(raf, height)
        writeShortLE(raf, x)
        writeShortLE(raf, y)
        writeIntLE(raf, compressedSize)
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
