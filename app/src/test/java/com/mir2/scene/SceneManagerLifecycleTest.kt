package com.mir2.scene

import android.graphics.Canvas
import org.junit.Assert.assertEquals
import org.junit.Test

class SceneManagerLifecycleTest {
    private class RecordingScene(
        private val name: String,
        private val events: MutableList<String>
    ) : Scene {
        override fun update(deltaNanos: Long) = Unit
        override fun draw(canvas: Canvas) = Unit
        override fun onEnter() { events += "$name:enter" }
        override fun onExit() { events += "$name:exit" }
    }

    @Test
    fun initializesAndSwitchesScenesWithExactlyOneLifecyclePair() {
        val events = mutableListOf<String>()
        val login = RecordingScene("login", events)
        val game = RecordingScene("game", events)
        val manager = SceneManager(login)

        manager.switchTo(login)
        manager.switchTo(game)
        manager.switchTo(game)

        assertEquals(
            listOf("login:enter", "login:exit", "game:enter"),
            events
        )
        assertEquals(game, manager.activeScene())
    }

    @Test
    fun exitsCurrentSceneBeforeEnteringReplacement() {
        val events = mutableListOf<String>()
        val first = RecordingScene("first", events)
        val second = RecordingScene("second", events)
        val manager = SceneManager(first)

        manager.switchTo(second)

        assertEquals(
            listOf("first:enter", "first:exit", "second:enter"),
            events
        )
    }
}
