package com.mir2.objects

/** Frame layout copied from the original human-action table. */
data class AnimationClip(
    val startFrame: Int,
    val frameCount: Int,
    val frameDurationMs: Long,
    val directionStride: Int = frameCount
) {
    init {
        require(startFrame >= 0)
        require(frameCount > 0)
        require(frameDurationMs > 0)
        require(directionStride >= frameCount)
    }

    /** Total clip duration without overflowing for externally supplied animation data. */
    val durationMs: Long
        get() = if (frameDurationMs > Long.MAX_VALUE / frameCount) Long.MAX_VALUE
        else frameDurationMs * frameCount
}

/** Original 10th-anniversary human WIL action ranges (600 frames per appearance). */
object HumanAnimation {
    val STAND = AnimationClip(startFrame = 0, frameCount = 4, frameDurationMs = 200, directionStride = 8)
    val WALK = AnimationClip(startFrame = 64, frameCount = 6, frameDurationMs = 90, directionStride = 8)
    val RUN = AnimationClip(startFrame = 128, frameCount = 6, frameDurationMs = 120, directionStride = 8)
    val HIT = AnimationClip(startFrame = 200, frameCount = 6, frameDurationMs = 85, directionStride = 8)
    val HEAVY_HIT = AnimationClip(startFrame = 264, frameCount = 6, frameDurationMs = 90, directionStride = 8)
    val BIG_HIT = AnimationClip(startFrame = 328, frameCount = 8, frameDurationMs = 70, directionStride = 8)
    val SPELL = AnimationClip(startFrame = 392, frameCount = 6, frameDurationMs = 60, directionStride = 8)
    val SIT = AnimationClip(startFrame = 456, frameCount = 2, frameDurationMs = 300, directionStride = 2)
    val STRUCK = AnimationClip(startFrame = 472, frameCount = 3, frameDurationMs = 70, directionStride = 8)
    val DIE = AnimationClip(startFrame = 536, frameCount = 4, frameDurationMs = 120, directionStride = 8)
}

class SpriteAnimator {
    fun frame(direction: Int, clip: AnimationClip, actionStartTimeMs: Long, nowMs: Long): Int =
        frameAtElapsed(direction, clip, elapsedMs(actionStartTimeMs, nowMs) / clip.frameDurationMs % clip.frameCount)

    /** Non-looping action frame; holds the final frame after the action completes. */
    fun frameOnce(direction: Int, clip: AnimationClip, actionStartTimeMs: Long, nowMs: Long): Int {
        val elapsedFrames = (elapsedMs(actionStartTimeMs, nowMs) / clip.frameDurationMs)
            .coerceAtMost((clip.frameCount - 1).toLong())
        return frameAtElapsed(direction, clip, elapsedFrames)
    }

    private fun elapsedMs(startMs: Long, nowMs: Long): Long {
        if (nowMs <= startMs) return 0L
        return try {
            Math.subtractExact(nowMs, startMs)
        } catch (_: ArithmeticException) {
            Long.MAX_VALUE
        }
    }

    private fun frameAtElapsed(direction: Int, clip: AnimationClip, elapsedFrames: Long): Int {
        val dir = direction.coerceIn(0, 7)
        return Math.addExact(
            Math.addExact(clip.startFrame, Math.multiplyExact(dir, clip.directionStride)),
            elapsedFrames.toInt()
        )
    }
}
