package com.mir2.core.resource

import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class WilFrameDecoderTest {
    private fun frame(width: Int, height: Int, rle: ByteArray): ByteArray {
        val b = ByteBuffer.allocate(10 + 256 * 4 + rle.size).order(ByteOrder.LITTLE_ENDIAN)
        b.putShort(width.toShort()).putShort(height.toShort())
            .putShort(7).putShort(9).put(1).put(256.toByte())
        repeat(256) { i ->
            // BGRA palette: index 1 is opaque RGB(10,20,30).
            if (i == 1) b.put(30.toByte()).put(20.toByte()).put(10.toByte()).put(0xff.toByte())
            else b.put(0.toByte()).put(0.toByte()).put(0.toByte()).put(0.toByte())
        }
        b.put(rle)
        return b.array()
    }

    @Test fun decodesTenByteHeaderBgraPaletteAndRle() {
        val bytes = frame(2, 2, byteArrayOf(0x81.toByte(), 1, 0x01, 0x01))
        val decoded = WilFrameDecoder.decode(bytes)
        assertEquals(2, decoded.width)
        assertEquals(7, decoded.anchorX)
        assertEquals(9, decoded.anchorY)
        assertEquals(1, decoded.shadow)
        assertEquals(0xff0a141e.toInt(), decoded.argb[0])
        assertEquals(0xff0a141e.toInt(), decoded.argb[1])
        assertEquals(0, decoded.argb[2])
        assertEquals(0, decoded.argb[3])
    }

    @Test fun rejectsTruncatedPalette() {
        val bytes = ByteBuffer.allocate(10).order(ByteOrder.LITTLE_ENDIAN)
            .putShort(1).putShort(1).putShort(0).putShort(0).put(0).put(0).array()
        try { WilFrameDecoder.decode(bytes); fail("expected failure") }
        catch (e: WilDecodeException) { assertEquals(WilDecodeError.PALETTE_TRUNCATED, e.error) }
    }

    @Test fun rejectsTruncatedRle() {
        val bytes = frame(1, 1, byteArrayOf())
        try { WilFrameDecoder.decode(bytes); fail("expected failure") }
        catch (e: WilDecodeException) { assertEquals(WilDecodeError.RLE_TRUNCATED, e.error) }
    }

    @Test fun rejectsRunThatCrossesRowBoundary() {
        val bytes = frame(2, 2, byteArrayOf(0x82.toByte(), 1))
        try { WilFrameDecoder.decode(bytes); fail("expected failure") }
        catch (e: WilDecodeException) { assertEquals(WilDecodeError.RLE_OVERRUN, e.error) }
    }

    @Test fun doesNotReadPastProvidedSlice() {
        val frame = frame(1, 1, byteArrayOf(0x80.toByte(), 1))
        val container = ByteArray(frame.size + 8)
        frame.copyInto(container, 4)
        try { WilFrameDecoder.decode(container, 4, frame.size - 1); fail("expected failure") }
        catch (e: WilDecodeException) { assertEquals(WilDecodeError.RLE_TRUNCATED, e.error) }
    }
}
