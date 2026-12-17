package com.mir2.engine

import android.view.MotionEvent

data class HotZone(val id: String, val left: Float, val top: Float, val right: Float, val bottom: Float) {
    fun contains(x: Float, y: Float) = x >= left && x < right && y >= top && y < bottom
}

class InputRouter {
    private val modalStack = ArrayDeque<List<HotZone>>()
    private val windows = ArrayDeque<List<HotZone>>()
    private val controls = mutableListOf<HotZone>()

    fun pushModal(zones: List<HotZone>) { modalStack.addLast(zones) }
    fun popModal() { if (modalStack.isNotEmpty()) modalStack.removeLast() }
    fun setWindows(value: List<List<HotZone>>) { windows.clear(); windows.addAll(value) }
    fun setControls(value: List<HotZone>) { controls.clear(); controls.addAll(value) }

    fun hitTest(x: Float, y: Float, sceneHit: (Float, Float) -> String?): String? {
        modalStack.lastOrNull()?.firstOrNull { it.contains(x, y) }?.let { return it.id }
        windows.lastOrNull()?.firstOrNull { it.contains(x, y) }?.let { return it.id }
        controls.asReversed().firstOrNull { it.contains(x, y) }?.let { return it.id }
        return sceneHit(x, y)
    }

    fun mapTouch(event: MotionEvent, scale: Float, offsetX: Float, offsetY: Float): Pair<Float, Float> {
        return ((event.x - offsetX) / scale) to ((event.y - offsetY) / scale)
    }
}
