package com.mir2.core.scene

/**
 * Maps MotionEvent pixel coordinates into the independent 320x200 hotzone space.
 * View dimensions and letterbox offsets are in dp; touch coordinates are physical px.
 */
class HotZoneViewport(
    viewWidthDp: Float,
    viewHeightDp: Float,
    density: Float,
    private val logicalWidth: Float = 320f,
    private val logicalHeight: Float = 200f
) {
    private val scale: Float
    private val offsetX: Float
    private val offsetY: Float
    private val densityScale: Float = density

    init {
        require(viewWidthDp.isFinite() && viewHeightDp.isFinite() && density.isFinite())
        require(viewWidthDp > 0f && viewHeightDp > 0f && density > 0f)
        require(logicalWidth.isFinite() && logicalHeight.isFinite())
        require(logicalWidth > 0f && logicalHeight > 0f)
        scale = minOf(viewWidthDp / logicalWidth, viewHeightDp / logicalHeight)
        offsetX = (viewWidthDp - logicalWidth * scale) / 2f
        offsetY = (viewHeightDp - logicalHeight * scale) / 2f
    }

    fun screenPxToLogical(xPx: Float, yPx: Float): LogicalHotPoint? {
        if (!xPx.isFinite() || !yPx.isFinite()) return null
        val xDp = xPx / densityScale
        val yDp = yPx / densityScale
        val right = offsetX + logicalWidth * scale
        val bottom = offsetY + logicalHeight * scale
        if (xDp < offsetX || yDp < offsetY || xDp >= right || yDp >= bottom) return null
        return LogicalHotPoint((xDp - offsetX) / scale, (yDp - offsetY) / scale)
    }
}
