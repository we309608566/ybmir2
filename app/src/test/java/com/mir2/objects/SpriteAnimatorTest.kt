package com.mir2.objects

import org.junit.Assert.assertEquals
import org.junit.Test

class SpriteAnimatorTest {
    private val animator = SpriteAnimator(
        directionStarts = intArrayOf(0, 10, 20, 30, 40, 50, 60, 70),
        framesPerDirection = 4,
        frameDurationMs = 100L
    )

    @Test
    fun selectsDirectionBlockAndActionStartFrame() {
        assertEquals(35, animator.frame(3, 5, 0L, 0L))
        assertEquals(75, animator.frame(7, 5, 0L, 0L))
    }

    @Test
    fun advancesAndWrapsFramesAtConfiguredDuration() {
        assertEquals(14, animator.frame(1, 2, 0L, 200L))
        assertEquals(15, animator.frame(1, 2, 0L, 300L))
        assertEquals(12, animator.frame(1, 2, 0L, 400L))
    }

    @Test
    fun clampsDirectionAndTreatsEarlierClockAsZeroElapsed() {
        assertEquals(72, animator.frame(99, 2, 500L, 100L))
        assertEquals(2, animator.frame(-1, 2, 0L, 0L))
    }
    @Test
    fun copiesDirectionTableAtConstruction() {
        val starts = intArrayOf(0, 10, 20, 30, 40, 50, 60, 70)
        val isolated = SpriteAnimator(starts, 4, 100L)
        starts[1] = 999
        assertEquals(10, isolated.frame(1, 0, 0L, 0L))
    }

}
