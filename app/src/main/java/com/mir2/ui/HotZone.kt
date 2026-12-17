package com.mir2.ui

import android.graphics.RectF

data class HotZone(val id: String, val rect: RectF) {
    fun contains(x: Float, y: Float) = rect.contains(x, y)
}
