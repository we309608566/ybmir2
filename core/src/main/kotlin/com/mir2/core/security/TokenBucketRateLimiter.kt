package com.mir2.core.security

/**
 * Thread-safe token bucket for ingress rate limiting.
 *
 * Call from the network ingress boundary before enqueuing commands. This class
 * only decides admission; callers must record rejections and close abusive peers
 * according to the protocol policy.
 */
class TokenBucketRateLimiter(
    private val capacity: Double,
    private val refillTokensPerSecond: Double,
    private val nowNanos: () -> Long = System::nanoTime
) {
    private var availableTokens = capacity
    private var lastRefillNanos = nowNanos()

    init {
        require(capacity > 0.0 && capacity.isFinite()) { "capacity must be finite and positive" }
        require(refillTokensPerSecond > 0.0 && refillTokensPerSecond.isFinite()) {
            "refill rate must be finite and positive"
        }
    }

    @Synchronized
    fun tryAcquire(cost: Double = 1.0): Boolean {
        require(cost > 0.0 && cost.isFinite()) { "cost must be finite and positive" }
        if (cost > capacity) return false
        refill()
        if (availableTokens + EPSILON < cost) return false
        availableTokens = (availableTokens - cost).coerceAtLeast(0.0)
        return true
    }

    @Synchronized
    fun available(): Double {
        refill()
        return availableTokens
    }

    private fun refill() {
        val now = nowNanos()
        val elapsed = (now - lastRefillNanos).coerceAtLeast(0L)
        if (elapsed == 0L) return
        val added = elapsed.toDouble() * refillTokensPerSecond / NANOS_PER_SECOND
        availableTokens = (availableTokens + added).coerceAtMost(capacity)
        lastRefillNanos = now
    }

    companion object {
        private const val NANOS_PER_SECOND = 1_000_000_000.0
        private const val EPSILON = 1e-9
    }
}
