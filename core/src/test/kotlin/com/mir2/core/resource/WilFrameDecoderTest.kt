package com.mir2.core.resource

import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class WilFrameDecoderTest {
    @Test fun decodesHeaderPaletteAndRle() {
        val b = ByteBuffer.allocate(14 + 6 + 4).order(ByteOrder.LITTLE_ENDIAN)
        b.putShort(2).putShort(2).putShort(7).putShort(9).put(0).put(2)
        b.put(255.toByte()).put(0).put(0) // palette[0]
        b.put(255.toByte()).put(10).put(20) // palette[1]
        b.put(0x81.toByte()).put(1) // two repeated palette index 1
        b.put(0x01).put(0x01) // two transparent pixels
        val frame = WilFrameDecoder.decode(b.array())
        assertEquals(2, frame.width)
        assertEquals(7, frame.anchorX)
        assertEquals(9, frame.anchorY)
        assertEquals(0xffff0a14.toInt(), frame.argb[0])
        assertEquals(0xffff0a14.toInt(), frame.argb[1])
        assertEquals(0, frame.argb[2])
        assertEquals(0, frame.argb[3])
    }

    @Test fun rejectsTruncatedRle() {
        val b = ByteBuffer.allocate(14 + 3).order(ByteOrder.LITTLE_ENDIAN)
        b.putShort(1).putShort(1).putShort(0).putShort(0).put(0).put(0)
        b.put(0x80.toByte())
        try { WilFrameDecoder.decode(b.array()); fail("expected failure") }
        catch (e: WilDecodeException) { assertEquals(WilDecodeError.RLE_TRUNCATED, e.error) }
    }
}
