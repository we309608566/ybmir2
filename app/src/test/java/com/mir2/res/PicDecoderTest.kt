package com.mir2.res

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.DeflaterOutputStream

class PicDecoderTest {
    @Test
    fun rejectsRawFramePayloadThatWouldOverlapTheNextIndexedFrame() {
        val file = java.io.File.createTempFile("mir2-frame-boundary", ".wzl")
        try {
            file.writeBytes(ByteArray(64))
            val header = WzlFrameHeader(
                false, 2, 2, 0, 0, 0, 0, 16,
                payloadCapacity = 4
            )
            assertThrows(IllegalArgumentException::class.java) {
                PicDecoder.readFramePayload(file, header, expectedSize = 8)
            }
        } finally {
            file.delete()
        }
    }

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
    fun decodesTwentyFourBitBgrFramePixels() {
        val header = WzlFrameHeader(false, 1, 1, 0, 0, 3, 0, 16, pixelFormat = 6)
        val pixels = PicDecoder.decodePixels(header, byteArrayOf(0x11, 0x22, 0x33))
        assertEquals(0xFF332211.toInt(), pixels.single())
    }

    @Test
    fun decodesThirtyTwoBitBgraFramePixelsAndPreservesAlpha() {
        val header = WzlFrameHeader(false, 1, 1, 0, 0, 4, 0, 16, pixelFormat = 7)
        val pixels = PicDecoder.decodePixels(header, byteArrayOf(0x11, 0x22, 0x33, 0x44))
        assertEquals(0x44332211, pixels.single())
    }

    @Test
    fun decodesRgb565FramePixels() {
        val header = WzlFrameHeader(true, 1, 1, -2, 3, 2, 0, 16)
        val pixels = PicDecoder.decodePixels(header, byteArrayOf(0x00, 0xF8.toByte(), 0, 0))
        assertEquals(0xFFF80000.toInt(), pixels.single())
    }
}
