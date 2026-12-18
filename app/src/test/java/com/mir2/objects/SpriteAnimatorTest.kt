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
    fun clampsDirectionAndTreatsEarlierClockAsZeroElapsed() {
        assertEquals(56, animator.frame(99, HumanAnimation.STAND, 500L, 100L))
        assertEquals(0, animator.frame(-1, HumanAnimation.STAND, 0L, 0L))
    }
}
