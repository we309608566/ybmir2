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
    fun decompressesZlibFramePayload() {
        val expected = byteArrayOf(1, 2, 3, 4, 0, 0, 0, 0)
        val compressed = ByteArrayOutputStream().also { output ->
            DeflaterOutputStream(output).use { it.write(expected) }
        }.toByteArray()
        assertArrayEquals(expected, PicDecoder.decompressPayload(compressed, expected.size))
    }

    @Test
    fun decodesBottomUpEightBitRowsAndFourBytePadding() {
        val header = WzlFrameHeader(false, 2, 2, 0, 0, 8, 0, 16)
        val raw = byteArrayOf(3, 4, 0, 0, 1, 2, 0, 0)
        val pixels = PicDecoder.decodePixels(header, raw)
        assertArrayEquals(intArrayOf(-8388608, -16744448, -8355840, -16777088), pixels)
    }

    @Test
    fun decodesRgb565FramePixels() {
        val header = WzlFrameHeader(true, 1, 1, -2, 3, 2, 0, 16)
        val pixels = PicDecoder.decodePixels(header, byteArrayOf(0x00, 0xF8.toByte()))
        assertEquals(0xFFF80000.toInt(), pixels.single())
    }

    @Test
    fun paletteIndexZeroUsesOriginalOpaqueBlackPaletteEntry() {
        val header = WzlFrameHeader(false, 1, 1, 0, 0, 1, 0, 16)
        assertEquals(0xFF000000.toInt(), PicDecoder.decodePixels(header, byteArrayOf(0))[0])
    }

    @Test
    fun rejectsCompressedPayloadThatCrossesNextIndexedFrameBoundary() {
        val file = File.createTempFile("mir2-compressed-boundary", ".wzl")
        try {
            file.writeBytes(ByteArray(64))
            val header = WzlFrameHeader(false, 2, 1, 0, 0, 8, 0, 16, payloadCapacity = 4)
            assertThrows(IllegalArgumentException::class.java) {
                PicDecoder.readFramePayload(file, header, minimumSize = 2, maximumSize = 4)
            }
        } finally {
            file.delete()
        }
    }

    @Test
    fun rejectsEmptyFramePayload() {
        val file = File.createTempFile("mir2-empty-frame", ".wzl")
        try {
            RandomAccessFile(file, "rw").use { it.setLength(16) }
            val header = WzlFrameHeader(false, 1, 1, 0, 0, 0, 0, 16, payloadCapacity = 0)
            assertThrows(IllegalArgumentException::class.java) {
                PicDecoder.readFramePayload(file, header, minimumSize = 1, maximumSize = 4)
            }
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
}
