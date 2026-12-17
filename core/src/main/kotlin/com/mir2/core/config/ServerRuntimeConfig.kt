package com.mir2.core.config

/** Explicit database queue capacity; no guessed default is permitted. */
data class DatabaseRuntimeConfig(
    val writerQueueCapacity: Int
) {
    init {
        require(writerQueueCapacity > 0) { "database writerQueueCapacity must be positive" }
    }
}

/** Complete runtime configuration currently consumed by the Android host. */
data class ServerRuntimeConfig(
    val packetSession: PacketSessionConfig,
    val database: DatabaseRuntimeConfig
)
