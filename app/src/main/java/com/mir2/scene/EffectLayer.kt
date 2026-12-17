package com.mir2.scene

import android.graphics.Canvas

class EffectLayer {
    private val drawables = mutableListOf<(Canvas) -> Unit>()
    fun replace(items: Collection<(Canvas) -> Unit>) { drawables.clear(); drawables.addAll(items) }
    fun draw(canvas: Canvas) = drawables.forEach { it(canvas) }
}
