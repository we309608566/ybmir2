package com.mir2.scene

import org.junit.Assert.assertEquals
import org.junit.Test

class SimulationDeltaTest {
    @Test fun preservesNormalFrameDelta() {
        assertEquals(16_000_000L, boundedSimulationDeltaNanos(16_000_000L))
    }

    @Test fun clampsLongPauseToOneHundredMilliseconds() {
        assertEquals(100_000_000L, boundedSimulationDeltaNanos(9_000_000_000L))
    }

    @Test fun rejectsNegativeDelta() {
        assertEquals(0L, boundedSimulationDeltaNanos(-1L))
    }

    @Test fun acceptsZeroAndExactLimit() {
        assertEquals(0L, boundedSimulationDeltaNanos(0L))
        assertEquals(100_000_000L, boundedSimulationDeltaNanos(100_000_000L))
    }
}
