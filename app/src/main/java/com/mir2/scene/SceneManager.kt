package com.mir2.scene

sealed interface Scene {
    fun update(deltaNanos: Long)
    fun draw(canvas: android.graphics.Canvas)
    fun onTap(x: Float, y: Float): Boolean = false
}

class SceneManager(initial: Scene) {
    @Volatile private var current: Scene = initial
    fun switchTo(scene: Scene) { current = scene }
    fun activeScene(): Scene = current
    fun update(deltaNanos: Long) = current.update(deltaNanos)
    fun draw(canvas: android.graphics.Canvas) = current.draw(canvas)
    fun onTap(x: Float, y: Float) = current.onTap(x, y)
}
