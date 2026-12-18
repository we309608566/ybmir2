package com.mir2.scene

/** Caps one simulation update so lifecycle pauses cannot cause large state jumps. */
internal fun boundedSimulationDeltaNanos(deltaNanos: Long): Long =
    deltaNanos.coerceAtLeast(0L).coerceAtMost(100_000_000L)
