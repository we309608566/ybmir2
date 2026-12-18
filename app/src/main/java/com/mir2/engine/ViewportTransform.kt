package com.mir2.engine

/**
 * Maps physical SurfaceView coordinates to the fixed 960x540 authored scene.
 *
 * The scene is uniformly scaled and centered; letterbox pixels are deliberately
 * excluded from hit testing so UI hot-zones and gameplay input share one space.
 */
data class ViewportTransform private constructor(
    val surfaceWidth: Int,
    val surfaceHeight: Int,
    val viewportOffsetX: Float,
    val viewportOffsetY: Float,
    val viewportScale: Float
) {
    // The authored scene occupies the complete logical viewport.
    val sceneOffsetX: Float = 0f
    val sceneOffsetY: Float = 0f
    val sceneScale: Float = 1f

    fun toScene(screenX: Float, screenY: Float): Pair<Float, Float> {
        require(viewportScale > 0f && viewportScale.isFinite()) { "Invalid viewport scale" }
        val viewportX = (screenX - viewportOffsetX) / viewportScale
        val viewportY = (screenY - viewportOffsetY) / viewportScale
        return ((viewportX - sceneOffsetX) / sceneScale) to
            ((viewportY - sceneOffsetY) / sceneScale)
    }

    fun containsScenePoint(screenX: Float, screenY: Float): Boolean {
        if (!screenX.isFinite() || !screenY.isFinite()) return false
        val right = viewportOffsetX + LOGICAL_WIDTH * viewportScale
        val bottom = viewportOffsetY + LOGICAL_HEIGHT * viewportScale
        return screenX >= viewportOffsetX && screenX < right &&
            screenY >= viewportOffsetY && screenY < bottom
    }

    companion object {
        const val LOGICAL_WIDTH = 960f
        const val LOGICAL_HEIGHT = 540f

        fun create(surfaceWidth: Int, surfaceHeight: Int): ViewportTransform? {
            if (surfaceWidth <= 0 || surfaceHeight <= 0) return null
            val scale = minOf(
                surfaceWidth.toFloat() / LOGICAL_WIDTH,
                surfaceHeight.toFloat() / LOGICAL_HEIGHT
            )
            if (scale <= 0f || !scale.isFinite()) return null
            val offsetX = (surfaceWidth - LOGICAL_WIDTH * scale) / 2f
            val offsetY = (surfaceHeight - LOGICAL_HEIGHT * scale) / 2f
            return ViewportTransform(surfaceWidth, surfaceHeight, offsetX, offsetY, scale)
        }
    }
}
