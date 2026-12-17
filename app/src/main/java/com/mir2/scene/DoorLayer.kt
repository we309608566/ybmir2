package com.mir2.scene

import android.graphics.Canvas
import com.mir2.objects.Door

class DoorLayer {
    private var doors: List<Door> = emptyList()
    fun replace(value: List<Door>) { doors = value.toList() }
    fun draw(canvas: Canvas, drawDoor: (Canvas, Door) -> Unit) {
        doors.forEach { drawDoor(canvas, it) }
    }
}
