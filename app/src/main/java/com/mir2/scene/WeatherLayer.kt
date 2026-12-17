package com.mir2.scene

import android.graphics.Canvas

class WeatherLayer {
    private val effects = mutableListOf<(Canvas, Long) -> Unit>()
    fun replace(value: Collection<(Canvas, Long) -> Unit>) { effects.clear(); effects.addAll(value) }
    fun draw(canvas: Canvas, frameTimeNanos: Long) { effects.forEach { it(canvas, frameTimeNanos) } }
}
