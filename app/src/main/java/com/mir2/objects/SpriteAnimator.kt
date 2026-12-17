package com.mir2.objects

data class AnimationClip(
    val startFrame: Int,
    val frameCount: Int,
    val frameDurationMs: Long
) {
    init {
        require(startFrame >= 0)
        require(frameCount > 0)
        require(frameDurationMs > 0)
    }
}

class SpriteAnimator(
    private val directionStarts: IntArray,
    private val framesPerDirection: Int,
    private val frameDurationMs: Long
) {
    init {
        require(directionStarts.size == 8) { "Mir2 actors require eight direction starts" }
        require(framesPerDirection > 0 && frameDurationMs > 0)
    }

    fun frame(direction: Int, actionStartFrame: Int, actionStartTimeMs: Long, nowMs: Long): Int {
        val dir = direction.coerceIn(0, 7)
        val elapsedFrames = ((nowMs - actionStartTimeMs).coerceAtLeast(0L) / frameDurationMs) % framesPerDirection
        return actionStartFrame + directionStarts[dir] + elapsedFrames.toInt()
    }
}
