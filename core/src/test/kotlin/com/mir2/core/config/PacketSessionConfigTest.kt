package com.mir2.core.config

import org.junit.Assert.assertEquals
import org.junit.Test

class PacketSessionConfigTest {
    @Test
    fun acceptsExplicitTransportLimits() {
        val config = PacketSessionConfig(
            maxSessions = 12,
            maxPacketLength = 4096,
            outboundQueueCapacity = 32,
            inboundRateCapacity = 20.0,
            inboundRateRefillPerSecond = 10.0
        )
        assertEquals(4096, config.maxPacketLength)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsPacketLengthBelowEnvelopeHeader() {
        PacketSessionConfig(1, 6, 1, 1.0, 1.0)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsNonFiniteRateLimit() {
        PacketSessionConfig(1, 7, 1, Double.POSITIVE_INFINITY, 1.0)
    }
}
