package com.mir2.core.security

import org.junit.Assert.*
import org.junit.Test

class TokenBucketRateLimiterTest {
    @Test fun allowsInitialBurstUpToCapacity() {
        var now = 0L
        val limiter = TokenBucketRateLimiter(3.0, 1.0) { now }
        assertTrue(limiter.tryAcquire())
        assertTrue(limiter.tryAcquire())
        assertTrue(limiter.tryAcquire())
        assertFalse(limiter.tryAcquire())
    }

    @Test fun refillsAccordingToMonotonicElapsedTime() {
        var now = 0L
        val limiter = TokenBucketRateLimiter(4.0, 2.0) { now }
        repeat(4) { assertTrue(limiter.tryAcquire()) }
        assertFalse(limiter.tryAcquire())
        now += 500_000_000L
        assertTrue(limiter.tryAcquire())
        assertFalse(limiter.tryAcquire())
    }

    @Test fun neverExceedsCapacityAfterLongIdle() {
        var now = 0L
        val limiter = TokenBucketRateLimiter(2.0, 10.0) { now }
        repeat(2) { assertTrue(limiter.tryAcquire()) }
        now += 10_000_000_000L
        assertEquals(2.0, limiter.available(), 1e-9)
    }

    @Test fun rejectsCostGreaterThanCapacity() {
        val limiter = TokenBucketRateLimiter(2.0, 1.0) { 0L }
        assertFalse(limiter.tryAcquire(3.0))
        assertEquals(2.0, limiter.available(), 1e-9)
    }
}
