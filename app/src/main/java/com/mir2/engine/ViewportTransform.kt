package com.mir2.engine

/**
 * Maps SurfaceView pixels through the original 1024x600 viewport into the
 * centered 960x540 authored scene. Artwork and hit zones use scene coordinates.
 */
data class ViewportTransform private constructor(
    val surfaceWidth: Int,
    val surfaceHeight: Int,
    val viewportOffsetX: Float,
    val viewportOffsetY: Float,
    val viewportScale: Float
) {
    val sceneOffsetX: Float = (VIEWPORT_WIDTH - LOGICAL_WIDTH) / 2f
    val sceneOffsetY: Float = (VIEWPORT_HEIGHT - LOGICAL_HEIGHT) / 2f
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
        val left = viewportOffsetX + sceneOffsetX * viewportScale
        val top = viewportOffsetY + sceneOffsetY * viewportScale
        val right = left + LOGICAL_WIDTH * viewportScale
        val bottom = top + LOGICAL_HEIGHT * viewportScale
        return screenX >= left && screenX < right && screenY >= top && screenY < bottom
    }

    companion object {
        const val VIEWPORT_WIDTH = 1024f
        const val VIEWPORT_HEIGHT = 600f
        const val LOGICAL_WIDTH = 960f
        const val LOGICAL_HEIGHT = 540f

        fun create(surfaceWidth: Int, surfaceHeight: Int): ViewportTransform? {
            if (surfaceWidth <= 0 || surfaceHeight <= 0) return null
            val scale = minOf(
                surfaceWidth.toFloat() / VIEWPORT_WIDTH,
                surfaceHeight.toFloat() / VIEWPORT_HEIGHT
            )
            if (scale <= 0f || !scale.isFinite()) return null
            val offsetX = (surfaceWidth - VIEWPORT_WIDTH * scale) / 2f
            val offsetY = (surfaceHeight - VIEWPORT_HEIGHT * scale) / 2f
            return ViewportTransform(surfaceWidth, surfaceHeight, offsetX, offsetY, scale)
        }
    }
}
