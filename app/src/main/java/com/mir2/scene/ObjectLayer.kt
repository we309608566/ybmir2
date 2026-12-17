package com.mir2.scene

import android.graphics.Canvas
import com.mir2.objects.SortByY
import com.mir2.objects.SortableObject

class ObjectLayer {
    private val objects = mutableListOf<SortableObject>()
    fun replace(items: Collection<SortableObject>) { objects.clear(); objects.addAll(items) }
    fun draw(canvas: Canvas, drawObject: (Canvas, Any) -> Unit) {
        objects.sortedWith(SortByY).forEach { drawObject(canvas, it.payload) }
    }
}
