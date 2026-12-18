package com.mir2.res

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile

class WzlTest {
    @Test
    fun zeroPayloadSizeKeepsRawFramePixelsAndFormatSixAlphaPlane() {
        val file = File.createTempFile("mir2-raw-wzl", ".wzl")
        try {
            RandomAccessFile(file, "rw").use { raf ->
                raf.setLength(37)
                raf.seek(16)
                raf.write(6) // format 6: BGR24 or RGB565 + packed alpha4
                raf.write(0) // uncompressed
                raf.write(0)
                raf.write(0)
                writeU16(raf, 2)
                writeU16(raf, 1)
                writeU16(raf, 0)
                writeU16(raf, 0)
                writeU32(raf, 0) // raw frame payload
                raf.write(byteArrayOf(0x00, 0xF8.toByte(), 0x1F, 0x00, 0xF0.toByte()))
            }
            val library = Wzl.open(file, WzxIndex("test", 0, intArrayOf(16)))
            val header = library.entries.single().header
            assertNotNull(header)
            assertEquals(2, header!!.width)
            assertEquals(1, header.height)
            assertEquals(6, header.pixelFormat)
            assertEquals(0, header.compressedSize)
            assertEquals(5, header.payloadCapacity)
            val raw = PicDecoder.readFramePayload(file, header, 5, 8, setOf(5, 6, 8))
            val pixels = PicDecoder.decodePixels(header, raw)
            assertEquals(0xFFF80000.toInt(), pixels[0])
            assertEquals(0x000000F8, pixels[1])
        } finally {
            file.delete()
        }
    }

    private fun writeU16(raf: RandomAccessFile, value: Int) {
        raf.write(value and 0xff)
        raf.write((value ushr 8) and 0xff)
    }

    private fun writeU32(raf: RandomAccessFile, value: Int) {
        raf.write(value and 0xff)
        raf.write((value ushr 8) and 0xff)
        raf.write((value ushr 16) and 0xff)
        raf.write((value ushr 24) and 0xff)
    }
}
