package com.mir2.core.config

/**
 * Explicit packet transport limits. There are deliberately no defaults: values
 * must come from the application's single configuration source or a verified
 * protocol profile before a PacketSessionRegistry can be created.
 */
data class PacketSessionConfig(
    val maxSessions: Int,
    val maxPacketLength: Int,
    val outboundQueueCapacity: Int,
    val inboundRateCapacity: Double,
    val inboundRateRefillPerSecond: Double
) {
    init {
        require(maxSessions > 0) { "maxSessions must be positive" }
        require(maxPacketLength in 7..0xFFFF) { "maxPacketLength must fit the packet envelope" }
        require(outboundQueueCapacity > 0) { "outboundQueueCapacity must be positive" }
        require(inboundRateCapacity > 0.0 && inboundRateCapacity.isFinite()) {
            "inboundRateCapacity must be finite and positive"
        }
        require(inboundRateRefillPerSecond > 0.0 && inboundRateRefillPerSecond.isFinite()) {
            "inboundRateRefillPerSecond must be finite and positive"
        }
    }
}
