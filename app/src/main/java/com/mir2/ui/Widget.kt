package com.mir2.ui

import android.graphics.Canvas
import android.graphics.RectF

abstract class Widget(val bounds: RectF) {
    open val visible: Boolean = true
    open fun hit(x: Float, y: Float): Boolean = visible && bounds.contains(x, y)
    abstract fun draw(canvas: Canvas)
}
