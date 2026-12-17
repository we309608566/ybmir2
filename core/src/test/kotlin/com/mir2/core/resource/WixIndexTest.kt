package com.mir2.core.resource

import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class WixIndexTest {
    @Test fun readsUnsignedLittleEndianAndSkipsMissingEntries() {
        val b = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
        b.putInt(10).putInt(0).putInt(30)
        val index = WixIndex.parse(b.array(), 50)
        assertEquals(WixIndex.FrameSlice(10, 20), index.frameSlice(0))
        assertEquals(null, index.frameSlice(1))
        assertEquals(WixIndex.FrameSlice(30, 20), index.frameSlice(2))
        assertNull(index.frameSlice(3))
    }

    @Test fun rejectsNonFourByteIndex() {
        try { WixIndex.parse(byteArrayOf(1, 2, 3), 10); fail("expected failure") }
        catch (e: WixIndexException) { assertEquals(WixError.INVALID_INDEX_LENGTH, e.error) }
    }
}
