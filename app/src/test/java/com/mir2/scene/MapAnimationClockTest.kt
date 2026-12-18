package com.mir2.scene

import org.junit.Assert.assertEquals
import org.junit.Test

class MapAnimationClockTest {
    @Test
    fun incrementsNormally() {
        assertEquals(1L, nextMapAnimationFrame(0L))
        assertEquals(42L, nextMapAnimationFrame(41L))
    }

    @Test
    fun saturatesAtLongMaximum() {
        assertEquals(Long.MAX_VALUE, nextMapAnimationFrame(Long.MAX_VALUE))
        assertEquals(Long.MAX_VALUE, nextMapAnimationFrame(Long.MAX_VALUE - 1L))
    }
}
