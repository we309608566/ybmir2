package com.mir2.core.resource

import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class WixIndexTest {
    private fun wix(vararg offsets: Int): ByteArray {
        val b = ByteBuffer.allocate(44 + offsets.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        b.put("Mir2 WIX resource index".toByteArray())
        while (b.position() < 40) b.put(0)
        b.putInt(offsets.size)
        offsets.forEach { b.putInt(it) }
        return b.array()
    }

    @Test fun readsUnsignedLittleEndianAndSkipsMissingEntries() {
        val index = WixIndex.parse(wix(10, 0, 30), 50)
        assertEquals(WixIndex.FrameSlice(10, 20), index.frameSlice(0))
        assertEquals(null, index.frameSlice(1))
        assertEquals(WixIndex.FrameSlice(30, 20), index.frameSlice(2))
        assertNull(index.frameSlice(3))
    }

    @Test fun rejectsOffsetsOutsideWilAndUnorderedOffsets() {
        try { WixIndex.parse(wix(10, 20), 20); fail("expected failure") }
        catch (e: WixIndexException) { assertEquals(WixError.OFFSET_OUT_OF_RANGE, e.error) }
        try { WixIndex.parse(wix(20, 10), 30); fail("expected failure") }
        catch (e: WixIndexException) { assertEquals(WixError.OFFSET_ORDER_INVALID, e.error) }
    }

    @Test fun rejectsMalformedHeaderOrCount() {
        try { WixIndex.parse(byteArrayOf(1, 2, 3), 10); fail("expected failure") }
        catch (e: WixIndexException) { assertEquals(WixError.INVALID_INDEX_LENGTH, e.error) }
        val bad = wix(10).also { ByteBuffer.wrap(it).order(ByteOrder.LITTLE_ENDIAN).putInt(40, 9) }
        try { WixIndex.parse(bad, 20); fail("expected failure") }
        catch (e: WixIndexException) { assertEquals(WixError.INVALID_ENTRY_COUNT, e.error) }
    }
}
