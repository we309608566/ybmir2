package com.mir2.engine

import android.graphics.Canvas
import android.view.SurfaceHolder
import java.util.concurrent.atomic.AtomicBoolean

class Loop(
    private val holder: SurfaceHolder,
    private val update: (Long) -> Unit,
    private val render: (Canvas) -> Unit
) {
    private val running = AtomicBoolean(false)
    @Volatile private var logicThread: Thread? = null
    @Volatile private var renderThread: Thread? = null

    fun start() {
        if (!running.compareAndSet(false, true)) return
        logicThread = Thread(::runLogic, "mir2-logic-loop").also { it.start() }
        renderThread = Thread(::runRender, "mir2-render-loop").also { it.start() }
    }

    fun stop() {
        running.set(false)
        logicThread?.interrupt()
        renderThread?.interrupt()
        join(logicThread)
        join(renderThread)
        logicThread = null
        renderThread = null
    }

    private fun runLogic() {
        val stepNs = 16_666_667L
        var previous = System.nanoTime()
        var accumulator = 0L
        while (running.get()) {
            val now = System.nanoTime()
            accumulator += (now - previous).coerceAtMost(stepNs * 10)
            previous = now
            var steps = 0
            while (accumulator >= stepNs && steps < MAX_CATCH_UP_STEPS && running.get()) {
                try {
                    update(stepNs)
                } catch (t: Throwable) {
                    android.util.Log.e(TAG, "Logic update failed", t)
                }
                accumulator -= stepNs
                steps++
            }
            if (steps == MAX_CATCH_UP_STEPS && accumulator >= stepNs) accumulator = 0
            sleepUntilNextStep(stepNs - accumulator.coerceAtMost(stepNs))
        }
    }

    private fun runRender() {
        val frameNs = 16_666_667L
        while (running.get()) {
            val started = System.nanoTime()
            var canvas: Canvas? = null
            try {
                canvas = holder.lockCanvas()
                if (canvas != null) render(canvas)
            } catch (t: Throwable) {
                if (running.get()) android.util.Log.e(TAG, "Render loop failed", t)
            } finally {
                if (canvas != null) {
                    try { holder.unlockCanvasAndPost(canvas) } catch (t: Throwable) {
                        android.util.Log.e(TAG, "Post canvas failed", t)
                    }
                }
            }
            sleepUntilNextStep(frameNs - (System.nanoTime() - started))
        }
    }

    private fun sleepUntilNextStep(nanos: Long) {
        if (nanos <= 0L) return
        try {
            Thread.sleep(nanos / 1_000_000L, (nanos % 1_000_000L).toInt())
        } catch (_: InterruptedException) {
            // Lifecycle stop wakes both loops immediately.
        }
    }

    private fun join(thread: Thread?) {
        try { thread?.join(1500) }
        catch (_: InterruptedException) { Thread.currentThread().interrupt() }
    }

    companion object {
        private const val MAX_CATCH_UP_STEPS = 5
        private const val TAG = "Mir2Loop"
    }
}
