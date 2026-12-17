package com.mir2.core.scene

import kotlin.math.min

/** Coordinates in the original client's logical canvas, independent of device pixels. */
data class LogicalPoint(val x: Float, val y: Float)

/** Device-pixel point. */
data class ScreenPoint(val x: Float, val y: Float)

/** Device-pixel rectangle occupied by the scaled logical canvas. */
data class ViewportRect(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float
) {
    fun contains(point: ScreenPoint): Boolean =
        point.x >= left && point.y >= top &&
            point.x < left + width && point.y < top + height
}

/**
 * Aspect-preserving logical canvas transform with centered letterboxing.
 *
 * Input coordinates are device pixels; returned coordinates are in the
 * original logical space. Touches in the letterbox are rejected rather than
 * clamped to an edge, preserving the original UI hit-test coordinate model.
 */
class LogicalViewport(
    val logicalWidth: Float = DEFAULT_LOGICAL_WIDTH,
    val logicalHeight: Float = DEFAULT_LOGICAL_HEIGHT
) {
    init {
        require(logicalWidth.isFinite() && logicalWidth > 0f)
        require(logicalHeight.isFinite() && logicalHeight > 0f)
    }

    var surfaceWidth: Float = 0f
        private set
    var surfaceHeight: Float = 0f
        private set
    var scale: Float = 0f
        private set
    var bounds: ViewportRect = ViewportRect(0f, 0f, 0f, 0f)
        private set

    val isConfigured: Boolean
        get() = scale > 0f

    fun configure(widthPixels: Int, heightPixels: Int) {
        require(widthPixels > 0 && heightPixels > 0) { "surface dimensions must be positive" }
        surfaceWidth = widthPixels.toFloat()
        surfaceHeight = heightPixels.toFloat()
        scale = min(surfaceWidth / logicalWidth, surfaceHeight / logicalHeight)
        val width = logicalWidth * scale
        val height = logicalHeight * scale
        bounds = ViewportRect(
            left = (surfaceWidth - width) / 2f,
            top = (surfaceHeight - height) / 2f,
            width = width,
            height = height
        )
    }

    fun screenToLogical(point: ScreenPoint): LogicalPoint? {
        if (!isConfigured || !bounds.contains(point)) return null
        return LogicalPoint(
            x = (point.x - bounds.left) / scale,
            y = (point.y - bounds.top) / scale
        )
    }

    fun logicalToScreen(point: LogicalPoint): ScreenPoint {
        check(isConfigured) { "viewport is not configured" }
        return ScreenPoint(
            x = bounds.left + point.x * scale,
            y = bounds.top + point.y * scale
        )
    }

    companion object {
        const val DEFAULT_LOGICAL_WIDTH = 640f
        const val DEFAULT_LOGICAL_HEIGHT = 480f
    }
}
