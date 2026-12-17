package com.mir2.objects

import android.graphics.Canvas

interface Drawable {
    val objy: Int
    fun draw(canvas: Canvas)
}
