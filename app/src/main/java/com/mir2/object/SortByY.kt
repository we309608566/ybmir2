package com.mir2.objects

data class SortableObject(val objy: Int, val stableOrder: Int, val payload: Any)

object SortByY : Comparator<SortableObject> {
    override fun compare(a: SortableObject, b: SortableObject): Int {
        val y = a.objy.compareTo(b.objy)
        return if (y != 0) y else a.stableOrder.compareTo(b.stableOrder)
    }
}
