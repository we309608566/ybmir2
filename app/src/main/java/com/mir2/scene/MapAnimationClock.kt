package com.mir2.scene

/** Advances the map animation clock without wrapping into negative frame indices. */
internal fun nextMapAnimationFrame(current: Long): Long =
    if (current == Long.MAX_VALUE) Long.MAX_VALUE else current + 1L
