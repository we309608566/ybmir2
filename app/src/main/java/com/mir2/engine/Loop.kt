package com.mir2.engine

import android.view.SurfaceHolder
import java.util.concurrent.atomic.AtomicBoolean

class Loop(
    private val holder: SurfaceHolder,
    private val update: (Long) -> Unit,
    private val render: (android.graphics.Canvas) -> Unit
) {
    private val running = AtomicBoolean(false)
    private var thread: Thread? = null

    fun start() {
        if (!running.compareAndSet(false, true)) return
        thread = Thread(::runLoop, "mir2-render-loop").also { it.start() }
    }

    fun stop() {
        running.set(false)
        thread?.interrupt()
        try { thread?.join(1500) } catch (_: InterruptedException) { Thread.currentThread().interrupt() }
        thread = null
    }

    private fun runLoop() {
        val stepNs = 16_666_667L
        var previous = System.nanoTime()
        var accumulator = 0L
        while (running.get()) {
            val now = System.nanoTime()
            accumulator += (now - previous).coerceAtMost(stepNs * 10)
            previous = now
            var steps = 0
            while (accumulator >= stepNs && steps < MAX_CATCH_UP_STEPS) {
                update(stepNs)
                accumulator -= stepNs
                steps++
            }
            if (steps == MAX_CATCH_UP_STEPS && accumulator >= stepNs) accumulator = 0
            var canvas: android.graphics.Canvas? = null
            try {
                canvas = holder.lockCanvas()
                if (canvas != null) render(canvas)
            } catch (t: Throwable) {
                if (running.get()) android.util.Log.e("Mir2Loop", "Render loop failed", t)
            } finally {
                if (canvas != null) {
                    try { holder.unlockCanvasAndPost(canvas) } catch (t: Throwable) {
                        android.util.Log.e("Mir2Loop", "Post canvas failed", t)
                    }
                }
            }
            val elapsed = System.nanoTime() - now
            val sleepNs = (stepNs - elapsed).coerceAtLeast(0L)
            if (sleepNs > 0) {
                try { Thread.sleep(sleepNs / 1_000_000L, (sleepNs % 1_000_000L).toInt()) }
                catch (_: InterruptedException) { /* lifecycle stop */ }
            }
        }
    }

    companion object { private const val MAX_CATCH_UP_STEPS = 5 }
}
