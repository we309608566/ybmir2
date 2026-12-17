package com.mir2.res

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile

class BinaryIndexTest {
    @Test
    fun readsWixHeaderAndOffsets() {
        val file = File.createTempFile("mir2-index", ".wix")
        try {
            RandomAccessFile(file, "rw").use { raf ->
                raf.write(ByteArray(40) { if (it == 0) 'M'.code.toByte() else 0 })
                writeIntLE(raf, 2)
                writeIntLE(raf, 7)
                writeIntLE(raf, 52)
                writeIntLE(raf, 60)
                raf.write(byteArrayOf(0, 0, 0, 0))
            }
            val index = Wix.read(file)
            assertEquals(2, index.size)
            assertEquals(7, index.versionFlag)
            assertEquals(52, index[0])
            assertEquals(60, index[1])
        } finally { file.delete() }
    }

    @Test
    fun readsAndValidatesWzlDirectoryChain() {
        val file = File.createTempFile("mir2-library", ".wzl")
        try {
            RandomAccessFile(file, "rw").use { raf ->
                raf.write(byteArrayOf('W'.code.toByte(), 'Z'.code.toByte(), 'L'.code.toByte(), '1'.code.toByte()))
                writeIntLE(raf, 2)
                writeIntLE(raf, 16)
                writeIntLE(raf, 28)
                writeIntLE(raf, 28)
                writeIntLE(raf, 0)
                writeIntLE(raf, 40)
                writeIntLE(raf, 0)
                writeIntLE(raf, 0)
                writeIntLE(raf, 41)
                raf.write(byteArrayOf(0, 0, 0, 0))
            }
            val library = Wzl.open(file)
            assertEquals(2, library.entries.size)
            assertEquals(28, library.entries[0].nextOffset)
            assertEquals(41, library.entries[1].dataOffset)
        } finally { file.delete() }
    }

    private fun writeIntLE(raf: RandomAccessFile, value: Int) {
        raf.write(value and 0xff)
        raf.write((value ushr 8) and 0xff)
        raf.write((value ushr 16) and 0xff)
        raf.write((value ushr 24) and 0xff)
    }
}
