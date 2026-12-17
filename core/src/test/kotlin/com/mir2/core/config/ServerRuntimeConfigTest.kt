package com.mir2.core.config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ServerRuntimeConfigTest {
    @Test
    fun acceptsExplicitPositiveDatabaseQueueCapacity() {
        val config = DatabaseRuntimeConfig(writerQueueCapacity = 32)
        assertEquals(32, config.writerQueueCapacity)
    }

    @Test
    fun rejectsMissingOrNonPositiveCapacityRepresentedAsInvalidValues() {
        assertThrows(IllegalArgumentException::class.java) {
            DatabaseRuntimeConfig(writerQueueCapacity = 0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            DatabaseRuntimeConfig(writerQueueCapacity = -1)
        }
    }
}
