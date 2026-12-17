package com.mir2.res

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.DeflaterOutputStream

class PicDecoderTest {
    @Test
    fun decompressesZlibFramePayload() {
        val expected = byteArrayOf(1, 2, 3, 4, 0, 0, 0, 0)
        val compressed = ByteArrayOutputStream().also { output ->
            DeflaterOutputStream(output).use { it.write(expected) }
        }.toByteArray()
        assertArrayEquals(expected, PicDecoder.decompressPayload(compressed, expected.size))
    }

    @Test
    fun decodesBottomUpEightBitRowsAndPadding() {
        val header = WzlFrameHeader(false, 2, 2, 0, 0, 8, 0, 16)
        val raw = byteArrayOf(3, 4, 0, 0, 1, 2, 0, 0)
        val pixels = PicDecoder.decodePixels(header, raw)
        assertArrayEquals(
            intArrayOf(0xFF800000.toInt(), 0xFF008000.toInt(), 0xFF808000.toInt(), 0xFF000080.toInt()),
            pixels
        )
    }

    @Test
    fun decodesRgb565FramePixels() {
        val header = WzlFrameHeader(true, 1, 1, -2, 3, 2, 0, 16)
        val pixels = PicDecoder.decodePixels(header, byteArrayOf(0x00, 0xF8.toByte(), 0, 0))
        assertEquals(0xFFF80000.toInt(), pixels.single())
    }
}
