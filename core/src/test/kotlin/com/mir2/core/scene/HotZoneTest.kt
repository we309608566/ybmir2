package com.mir2.core.scene

import org.junit.Assert.*
import org.junit.Test

class HotZoneTest {
    @Test fun topmostZoneWinsAndHotReplacementIsAtomic() {
        val low = HotZone("low", 1, "main", HotZone.Shape.Rect(10f, 10f, 40f, 20f))
        val high = HotZone("high", 10, "main", HotZone.Shape.Rect(20f, 10f, 40f, 20f))
        val table = HotZoneTable(listOf(low, high))
        assertEquals("high", table.hit(LogicalHotPoint(25f, 15f))?.id)
        table.replace(listOf(low))
        assertEquals("low", table.hit(LogicalHotPoint(25f, 15f))?.id)
        assertNull(table.hit(LogicalHotPoint(100f, 100f)))
    }

    @Test fun polygonHitTest() {
        val poly = HotZone("poly", 1, "main", HotZone.Shape.Poly(
            listOf(LogicalHotPoint(0f, 0f), LogicalHotPoint(10f, 0f), LogicalHotPoint(5f, 10f))
        ))
        assertTrue(poly.contains(LogicalHotPoint(5f, 4f)))
        assertFalse(poly.contains(LogicalHotPoint(9f, 9f)))
    }
}
