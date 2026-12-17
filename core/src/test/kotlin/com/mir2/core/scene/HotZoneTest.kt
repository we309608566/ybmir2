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

    @Test fun rejectsInvalidRectanglesAndDegeneratePolygons() {
        assertThrows(IllegalArgumentException::class.java) {
            HotZone("zero", 0, "main", HotZone.Shape.Rect(0f, 0f, 0f, 10f))
        }
        assertThrows(IllegalArgumentException::class.java) {
            HotZone("nan", 0, "main", HotZone.Shape.Rect(Float.NaN, 0f, 10f, 10f))
        }
        assertThrows(IllegalArgumentException::class.java) {
            HotZone("line", 0, "main", HotZone.Shape.Poly(
                listOf(LogicalHotPoint(0f, 0f), LogicalHotPoint(1f, 1f), LogicalHotPoint(2f, 2f))
            ))
        }
        assertThrows(IllegalArgumentException::class.java) {
            LogicalHotPoint(Float.POSITIVE_INFINITY, 0f)
        }
    }

    @Test fun tableTakesDefensiveSnapshotOfPolygonPoints() {
        val points = mutableListOf(
            LogicalHotPoint(0f, 0f),
            LogicalHotPoint(10f, 0f),
            LogicalHotPoint(5f, 10f)
        )
        val zone = HotZone("poly", 1, "main", HotZone.Shape.Poly(points))
        val table = HotZoneTable(listOf(zone))

        points[0] = LogicalHotPoint(100f, 100f)

        assertEquals("poly", table.hit(LogicalHotPoint(5f, 4f))?.id)
        assertNull(table.hit(LogicalHotPoint(5f, 4f).copy(x = 100f)))
    }

    @Test fun hitTestUsesRequestedPage() {
        val main = HotZone("main", 1, "main", HotZone.Shape.Rect(0f, 0f, 10f, 10f))
        val login = HotZone("login", 2, "login", HotZone.Shape.Rect(0f, 0f, 10f, 10f))
        val table = HotZoneTable(listOf(main, login))
        assertEquals("login", table.hitTest(LogicalHotPoint(5f, 5f), "login")?.id)
        assertEquals("main", table.hitTest(LogicalHotPoint(5f, 5f), "main")?.id)
    }
}
