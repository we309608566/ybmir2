package com.mir2.scene

import android.graphics.Canvas
import com.mir2.objects.Drawable

class BodyLayer {
    private var bodies: List<Drawable> = emptyList()
    fun replace(value: List<Drawable>) { bodies = value.toList() }
    fun draw(canvas: Canvas) { bodies.forEach { it.draw(canvas) } }
}
