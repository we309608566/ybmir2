package com.mir2.core.scene

import kotlin.math.abs

data class LogicalHotPoint(val x: Float, val y: Float) {
    init {
        require(x.isFinite() && y.isFinite()) { "hotzone point coordinates must be finite" }
    }
}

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

    init {
        require(id.isNotBlank()) { "hotzone id must not be blank" }
        require(page.isNotBlank()) { "hotzone page must not be blank" }
        when (val value = shape) {
            is Shape.Rect -> {
                require(value.left.isFinite() && value.top.isFinite()) {
                    "rectangle origin must be finite"
                }
                require(value.width.isFinite() && value.height.isFinite() &&
                    value.width > 0f && value.height > 0f
                ) { "rectangle dimensions must be finite and positive" }
                require((value.left + value.width).isFinite() &&
                    (value.top + value.height).isFinite()
                ) { "rectangle bounds overflow" }
            }
            is Shape.Poly -> {
                require(value.points.size >= 3) { "polygon requires at least three points" }
                val twiceArea = value.points.indices.sumOf { index ->
                    val current = value.points[index]
                    val next = value.points[(index + 1) % value.points.size]
                    current.x.toDouble() * next.y.toDouble() -
                        next.x.toDouble() * current.y.toDouble()
                }
                require(abs(twiceArea) > 1e-6) { "polygon area must be non-zero" }
            }
        }
    }

    fun contains(point: LogicalHotPoint): Boolean = when (val s = shape) {
        is Shape.Rect -> point.x >= s.left && point.y >= s.top &&
            point.x < s.left + s.width && point.y < s.top + s.height
        is Shape.Poly -> polygonContains(s.points, point)
    }

    companion object {
        private fun polygonContains(points: List<LogicalHotPoint>, p: LogicalHotPoint): Boolean {
            var inside = false
            var j = points.lastIndex
            for (i in points.indices) {
                val a = points[i]
                val b = points[j]
                if ((a.y > p.y) != (b.y > p.y) &&
                    p.x < (b.x - a.x) * (p.y - a.y) / (b.y - a.y) + a.x
                ) inside = !inside
                j = i
            }
            return inside
        }
    }
}

/** 320x200 logical hit testing. Input is already mapped from physical screen coordinates. */
class HotZoneTable(zones: List<HotZone>) {
    @Volatile private var currentPage: String = "main"
    @Volatile private var currentZones: List<HotZone> = immutableSnapshot(zones)

    fun hitTest(point: LogicalHotPoint, page: String): HotZone? =
        currentZones.asReversed().firstOrNull { it.page == page && it.contains(point) }

    fun hit(point: LogicalHotPoint): HotZone? =
        currentZones.asReversed().firstOrNull { it.page == currentPage && it.contains(point) }

    @Synchronized fun replace(zones: List<HotZone>) {
        currentZones = immutableSnapshot(zones)
    }

    fun setPage(page: String) {
        require(page.isNotBlank()) { "hotzone page must not be blank" }
        currentPage = page
    }

    private companion object {
        fun immutableSnapshot(zones: List<HotZone>): List<HotZone> =
            zones.map { zone ->
                val shape = when (val value = zone.shape) {
                    is HotZone.Shape.Rect -> value.copy()
                    is HotZone.Shape.Poly -> HotZone.Shape.Poly(value.points.toList())
                }
                zone.copy(shape = shape)
            }.sortedBy { it.z }
    }
}
