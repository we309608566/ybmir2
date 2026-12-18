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
    directionStarts: IntArray,
    private val framesPerDirection: Int,
    private val frameDurationMs: Long
) {
    private val directionStarts = directionStarts.copyOf()

    init {
        require(this.directionStarts.size == 8) { "Mir2 actors require eight direction starts" }
        require(this.directionStarts.all { it >= 0 }) { "Direction frame starts must be non-negative" }
        require(framesPerDirection > 0 && frameDurationMs > 0)
    }

    fun frame(direction: Int, actionStartFrame: Int, actionStartTimeMs: Long, nowMs: Long): Int {
        require(actionStartFrame >= 0) { "Action start frame must be non-negative" }
        val dir = direction.coerceIn(0, 7)
        val elapsedFrames = ((nowMs - actionStartTimeMs).coerceAtLeast(0L) / frameDurationMs) % framesPerDirection
        return Math.addExact(Math.addExact(actionStartFrame, directionStarts[dir]), elapsedFrames.toInt())
    }
}
