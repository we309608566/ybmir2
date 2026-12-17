package com.mir2.core.server

import org.junit.Assert.assertEquals
import org.junit.Test

class LogicalServiceRegistryTest {
    @Test
    fun startsInDeclaredOrderAndDoesNotDuplicate() {
        val events = mutableListOf<ServiceLifecycleEvent>()
        val registry = LogicalServiceRegistry(events::add)

        registry.startAll()
        registry.startAll()

        assertEquals(
            listOf(
                LogicalService.LOG_GATE,
                LogicalService.GAME_GATE,
                LogicalService.SEL_GATE,
                LogicalService.LOGIN_SRV,
                LogicalService.GAME_SRV,
                LogicalService.DB_SRV
            ),
            registry.snapshot()
        )
        assertEquals(6, events.size)
        assertEquals((1..6).toList(), events.map { it.ordinal })
        assertEquals(
            listOf(
                LogicalServiceState.READY,
                LogicalServiceState.READY,
                LogicalServiceState.READY,
                LogicalServiceState.READY,
                LogicalServiceState.READY,
                LogicalServiceState.READY
            ),
            events.map { it.state }
        )
    }

    @Test
    fun stopsInReverseOrderAndCanRestart() {
        val events = mutableListOf<ServiceLifecycleEvent>()
        val registry = LogicalServiceRegistry(events::add)

        registry.startAll()
        registry.stopAll()

        assertEquals(emptyList<LogicalService>(), registry.snapshot())
        assertEquals(
            listOf(
                LogicalService.DB_SRV,
                LogicalService.GAME_SRV,
                LogicalService.LOGIN_SRV,
                LogicalService.SEL_GATE,
                LogicalService.GAME_GATE,
                LogicalService.LOG_GATE
            ),
            events.takeLast(6).map { it.service }
        )
        assertEquals(
            List(6) { LogicalServiceState.STOPPED },
            events.takeLast(6).map { it.state }
        )

        registry.startAll()
        assertEquals(18, events.size)
        assertEquals(6, registry.snapshot().size)
    }
}
