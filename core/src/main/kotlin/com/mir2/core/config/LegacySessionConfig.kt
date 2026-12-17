package com.mir2.core.config

/** Explicit limits for the classic #...! legacy stream transport. */
data class LegacySessionConfig(
    val maxSessions: Int,
    val outboundQueueCapacity: Int,
    val inboundRateCapacity: Double,
    val inboundRateRefillPerSecond: Double
) {
    init {
        require(maxSessions > 0) { "maxSessions must be positive" }
        require(outboundQueueCapacity > 0) { "outboundQueueCapacity must be positive" }
        require(inboundRateCapacity > 0.0 && inboundRateCapacity.isFinite()) {
            "inboundRateCapacity must be finite and positive"
        }
        require(inboundRateRefillPerSecond > 0.0 && inboundRateRefillPerSecond.isFinite()) {
            "inboundRateRefillPerSecond must be finite and positive"
        }
    }
}
