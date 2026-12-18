package com.mir2.res

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.util.zip.DeflaterOutputStream

class PicDecoderTest {
    @Test
    fun rejectsRawFramePayloadThatWouldOverlapTheNextIndexedFrame() {
        val file = java.io.File.createTempFile("mir2-frame-boundary", ".wzl")
        try {
            file.writeBytes(ByteArray(64))
            val header = WzlFrameHeader(
                false, 2, 2, 0, 0, 0, 0, 16,
                payloadCapacity = 3
            )
            assertThrows(IllegalArgumentException::class.java) {
                PicDecoder.readFramePayload(file, header, minimumSize = 4, maximumSize = 8)
            }
            assertThrows(IllegalArgumentException::class.java) {
                PicDecoder.readFramePayload(file, header.copy(payloadCapacity = 0), minimumSize = 4, maximumSize = 8)
            }
        } finally {
            file.delete()
        }
    }

    @Test
    fun rejectsAnEmptyIndexedRawFrameRegion() {
        val file = File.createTempFile("mir2-empty-frame", ".wzl")
        try {
            file.writeBytes(ByteArray(64))
            val header = WzlFrameHeader(
                false, 2, 1, 0, 0, 0, 0, 16,
                payloadCapacity = 0
            )
            assertThrows(IllegalArgumentException::class.java) {
                PicDecoder.readFramePayload(file, header, minimumSize = 2, maximumSize = 4)
            }
        } finally {
            file.delete()
        }
    }

    @Test
    fun rejectsCompressedFramePayloadThatWouldOverlapTheNextIndexedFrame() {
        val file = File.createTempFile("mir2-compressed-boundary", ".wzl")
        try {
            file.writeBytes(ByteArray(64))
            val header = WzlFrameHeader(
                false, 2, 1, 0, 0, 8, 0, 16,
                payloadCapacity = 4
            )
            assertThrows(IllegalArgumentException::class.java) {
                PicDecoder.readFramePayload(file, header, minimumSize = 2, maximumSize = 4)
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
    @Test
    fun decodesTransparentPaletteIndexZeroAndPackedRows() {
        val header = WzlFrameHeader(false, 2, 1, 0, 0, 0, 0, 16)
        val pixels = PicDecoder.decodePixels(header, byteArrayOf(0, 1))
        assertEquals(0, pixels[0])
        assertEquals(0xFF800000.toInt(), pixels[1])
    }

    @Test
    fun readsRawUncompressedPayloadFromFrameRegion() {
        val file = File.createTempFile("mir2-raw-frame", ".wzl")
        val raw = byteArrayOf(1, 2, 3, 4)
        try {
            RandomAccessFile(file, "rw").use { raf ->
                raf.seek(16)
                raf.write(raw)
            }
            val header = WzlFrameHeader(false, 2, 1, 0, 0, 0, 0, 16, payloadCapacity = 4)
            assertArrayEquals(raw, PicDecoder.readFramePayload(file, header, 2, 4))
        } finally {
            file.delete()
        }
    }

    @Test
    fun acceptsPackedRowsInCompressedPayloads() {
        val packed = byteArrayOf(5, 6)
        val compressed = ByteArrayOutputStream().also { output ->
            DeflaterOutputStream(output).use { it.write(packed) }
        }.toByteArray()
        assertArrayEquals(packed, PicDecoder.decompressPayloadRange(compressed, 2, 4))
    }

    @Test
    fun decodesPackedRgb565WithFourBitAlphaInFormatSixFrames() {
        val header = WzlFrameHeader(false, 2, 1, 0, 0, 5, 0, 16, pixelFormat = 6)
        val pixels = PicDecoder.decodePixels(header, byteArrayOf(0x00, 0xF8.toByte(), 0x1F, 0x00, 0xF0.toByte()))
        assertEquals(0xFFF80000.toInt(), pixels[0])
        assertEquals(0x000000F8, pixels[1])
    }

}
