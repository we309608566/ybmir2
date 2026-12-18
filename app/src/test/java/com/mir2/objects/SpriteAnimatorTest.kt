package com.mir2.objects

import org.junit.Assert.assertEquals
import org.junit.Test

class SpriteAnimatorTest {
    private val animator = SpriteAnimator()

    @Test
    fun standUsesFourFramesAndEightFrameDirectionStride() {
        assertEquals(0, animator.frame(0, HumanAnimation.STAND, 0L, 0L))
        assertEquals(8, animator.frame(1, HumanAnimation.STAND, 0L, 0L))
        assertEquals(56, animator.frame(7, HumanAnimation.STAND, 0L, 0L))
        assertEquals(3, animator.frame(0, HumanAnimation.STAND, 0L, 600L))
        assertEquals(0, animator.frame(0, HumanAnimation.STAND, 0L, 800L))
    }

    @Test
    fun walkAndRunUseTheirOriginalFrameRangesAndTiming() {
        assertEquals(64, animator.frame(0, HumanAnimation.WALK, 0L, 0L))
        assertEquals(72, animator.frame(1, HumanAnimation.WALK, 0L, 0L))
        assertEquals(120, animator.frame(7, HumanAnimation.WALK, 0L, 0L))
        assertEquals(128, animator.frame(0, HumanAnimation.RUN, 0L, 0L))
        assertEquals(184, animator.frame(7, HumanAnimation.RUN, 0L, 0L))
        assertEquals(65, animator.frame(0, HumanAnimation.WALK, 0L, 90L))
        assertEquals(129, animator.frame(0, HumanAnimation.RUN, 0L, 120L))
    }

    @Test
    fun combatAndStateClipsStayInsideThe600FrameHumanAppearance() {
        val clips = listOf(
            HumanAnimation.HIT,
            HumanAnimation.HEAVY_HIT,
            HumanAnimation.BIG_HIT,
            HumanAnimation.SPELL,
            HumanAnimation.SIT,
            HumanAnimation.STRUCK,
            HumanAnimation.DIE
        )
        clips.forEach { clip ->
            val lastDirectionLastFrame = animator.frame(
                7,
                clip,
                0L,
                (clip.frameCount - 1L) * clip.frameDurationMs
            )
            assertEquals(true, lastDirectionLastFrame < 600)
            assertEquals(
                clip.startFrame + 7 * clip.directionStride + clip.frameCount - 1,
                lastDirectionLastFrame
            )
        }
    }

    @Test
    fun oneShotActionsHoldTheirLastFrameInsteadOfLooping() {
        assertEquals(200, animator.frameOnce(0, HumanAnimation.HIT, 0L, 0L))
        assertEquals(205, animator.frameOnce(0, HumanAnimation.HIT, 0L, 425L))
        assertEquals(205, animator.frameOnce(0, HumanAnimation.HIT, 0L, 5_000L))
        assertEquals(261, animator.frameOnce(7, HumanAnimation.HIT, 0L, 5_000L))
        assertEquals(539, animator.frameOnce(0, HumanAnimation.DIE, 0L, 10_000L))
    }

    @Test
    fun clipDurationSaturatesInsteadOfOverflowing() {
        val clip = AnimationClip(
            startFrame = 0,
            frameCount = Int.MAX_VALUE,
            frameDurationMs = Long.MAX_VALUE,
            directionStride = Int.MAX_VALUE
        )
        assertEquals(Long.MAX_VALUE, clip.durationMs)
        assertEquals(480L, HumanAnimation.DIE.durationMs)
    }

    @Test
    fun elapsedTimeDoesNotOverflowForExtremeClockValues() {
        assertEquals(
            205,
            animator.frameOnce(0, HumanAnimation.HIT, Long.MIN_VALUE, Long.MAX_VALUE)
        )
    }

    @Test
    fun clampsDirectionAndTreatsEarlierClockAsZeroElapsed() {
        assertEquals(56, animator.frame(99, HumanAnimation.STAND, 500L, 100L))
        assertEquals(0, animator.frame(-1, HumanAnimation.STAND, 0L, 0L))
    }
}
