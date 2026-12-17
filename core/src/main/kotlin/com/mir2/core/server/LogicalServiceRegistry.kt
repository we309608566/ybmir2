package com.mir2.core.server

/**
 * M0 logical service lifecycle registry.
 *
 * These are in-process service roles, not six independent network daemons yet.
 * A single host thread owns lifecycle transitions; network and business workers
 * are introduced in later milestones.
 */
enum class LogicalService(val displayName: String) {
    LOG_GATE("LogGate"),
    GAME_GATE("GameGate"),
    SEL_GATE("SelGate"),
    LOGIN_SRV("LoginSrv"),
    GAME_SRV("GameSrv"),
    DB_SRV("DBSrv")
}

enum class LogicalServiceState {
    STOPPED,
    READY
}

data class ServiceLifecycleEvent(
    val service: LogicalService,
    val state: LogicalServiceState,
    val ordinal: Int
)

class LogicalServiceRegistry(
    private val onEvent: (ServiceLifecycleEvent) -> Unit
) {
    private val started = mutableListOf<LogicalService>()

    @Synchronized
    fun startAll() {
        LogicalService.entries.forEach { service ->
            if (service !in started) {
                started += service
                onEvent(
                    ServiceLifecycleEvent(
                        service = service,
                        state = LogicalServiceState.READY,
                        ordinal = started.size
                    )
                )
            }
        }
    }

    @Synchronized
    fun stopAll() {
        started.asReversed().forEachIndexed { index, service ->
            onEvent(
                ServiceLifecycleEvent(
                    service = service,
                    state = LogicalServiceState.STOPPED,
                    ordinal = index + 1
                )
            )
        }
        started.clear()
    }

    @Synchronized
    fun snapshot(): List<LogicalService> = started.toList()
}
