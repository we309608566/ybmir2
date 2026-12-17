package com.mir.mobile.core

/** Original-client logical canvas and map geometry. Screen scaling is handled by LogicalViewport. */
object CanvasSpec {
    const val CELL_WIDTH = 48
    const val CELL_HEIGHT = 32
    const val DESIGN_WIDTH = 1024
    const val DESIGN_HEIGHT = 600
    const val LIGHT_COUNT = 11
    const val VIEW_EXTRA = 6
}
data class GridOffset(val x: Int, val y: Int, val viewRangeX: Int, val viewRangeY: Int)
fun gridOffset(screenWidth: Int, screenHeight: Int): GridOffset {
    val ox = screenWidth / 2 / CanvasSpec.CELL_WIDTH
    val oy = screenHeight / 2 / CanvasSpec.CELL_HEIGHT - 1
    return GridOffset(ox, oy, ox + CanvasSpec.VIEW_EXTRA, oy + CanvasSpec.VIEW_EXTRA)
}
