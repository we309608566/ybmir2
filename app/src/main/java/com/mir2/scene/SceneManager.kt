package com.mir2.scene

sealed interface Scene {
    fun update(deltaNanos: Long)
    fun draw(canvas: android.graphics.Canvas)
    fun onTap(x: Float, y: Float): Boolean = false
    /** Called once when this scene becomes active. */
    fun onEnter() = Unit
    /** Called once after this scene stops being active; release scene-owned work here. */
    fun onExit() = Unit
}

class SceneManager(initial: Scene) {
    @Volatile private var current: Scene = initial

    init { initial.onEnter() }
    @Synchronized
    fun switchTo(scene: Scene) {
        val previous = current
        if (previous === scene) return
        previous.onExit()
        current = scene
        scene.onEnter()
    }
    @Synchronized fun activeScene(): Scene = current
    @Synchronized fun update(deltaNanos: Long) = current.update(deltaNanos)
    @Synchronized fun draw(canvas: android.graphics.Canvas) = current.draw(canvas)
    @Synchronized fun onTap(x: Float, y: Float) = current.onTap(x, y)
}
