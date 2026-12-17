package com.mir2.core.transport

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class OutboundBytesTest {
    @Test
    fun constructorCopiesCallerBuffer() {
        val source = byteArrayOf(1, 2, 3)
        val queued = OutboundBytes(source)
        source[0] = 99
        assertArrayEquals(byteArrayOf(1, 2, 3), queued.copyToByteArray())
    }

    @Test
    fun returnedBufferIsDefensiveCopy() {
        val queued = OutboundBytes(byteArrayOf(4, 5, 6))
        val first = queued.copyToByteArray()
        first[1] = 99
        assertArrayEquals(byteArrayOf(4, 5, 6), queued.copyToByteArray())
        assertEquals(3, queued.size)
    }
}
