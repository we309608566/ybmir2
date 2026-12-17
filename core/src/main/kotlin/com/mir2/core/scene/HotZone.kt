package com.mir2.core.scene

data class LogicalHotPoint(val x: Float, val y: Float)
data class HotZone(
    val id: String,
    val z: Int,
    val page: String,
    val shape: Shape
) {
    sealed interface Shape {
        data class Rect(val left: Float, val top: Float, val width: Float, val height: Float) : Shape
        data class Poly(val points: List<LogicalHotPoint>) : Shape
    }

    fun contains(point: LogicalHotPoint): Boolean = when (val s = shape) {
        is Shape.Rect -> point.x >= s.left && point.y >= s.top &&
            point.x < s.left + s.width && point.y < s.top + s.height
        is Shape.Poly -> polygonContains(s.points, point)
    }

    companion object {
        private fun polygonContains(points: List<LogicalHotPoint>, p: LogicalHotPoint): Boolean {
            if (points.size < 3) return false
            var inside = false
            var j = points.lastIndex
            for (i in points.indices) {
                val a = points[i]
                val b = points[j]
                if ((a.y > p.y) != (b.y > p.y) &&
                    p.x < (b.x - a.x) * (p.y - a.y) / (b.y - a.y) + a.x) inside = !inside
                j = i
            }
            return inside
        }
    }
}

/** 320x200 logical hit testing. Input is already mapped from physical screen coordinates. */
class HotZoneTable(zones: List<HotZone>) {
    private val ordered = zones.sortedBy { it.z }
    fun hitTest(point: LogicalHotPoint, page: String): HotZone? =
        currentZones.asReversed().firstOrNull { it.page == page && it.contains(point) }

    @Volatile private var currentPage: String = "main"
    @Volatile private var currentZones: List<HotZone> = ordered

    fun hit(point: LogicalHotPoint): HotZone? =
        currentZones.asReversed().firstOrNull { it.page == currentPage && it.contains(point) }

    @Synchronized fun replace(zones: List<HotZone>) {
        currentZones = zones.sortedBy { it.z }
    }
    fun setPage(page: String) { currentPage = page }
}
