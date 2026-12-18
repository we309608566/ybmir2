package com.mir2.engine

import android.graphics.Canvas
import android.view.SurfaceHolder
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

class Loop(
    private val holder: SurfaceHolder,
    private val update: (Long) -> Unit,
    private val render: (Canvas) -> Unit
) {
    private val running = AtomicBoolean(false)
    private val generation = AtomicLong(0)
    @Volatile private var logicThread: Thread? = null
    @Volatile private var renderThread: Thread? = null

    @Synchronized
    fun start() {
        check(logicThread?.isAlive != true && renderThread?.isAlive != true) {
            "Previous game loop threads have not terminated"
        }
        if (!running.compareAndSet(false, true)) return
        val runGeneration = generation.incrementAndGet()
        logicThread = Thread({ runLogic(runGeneration) }, "mir2-logic-loop").also { it.start() }
        renderThread = Thread({ runRender(runGeneration) }, "mir2-render-loop").also { it.start() }
    }

    @Synchronized
    fun stop() {
        running.set(false)
        generation.incrementAndGet()
        logicThread?.interrupt()
        renderThread?.interrupt()
        join(logicThread)
        join(renderThread)
        if (logicThread?.isAlive != true) logicThread = null
        if (renderThread?.isAlive != true) renderThread = null
    }

    /** True only after both worker threads have actually exited. */
    fun isTerminated(): Boolean = logicThread?.isAlive != true && renderThread?.isAlive != true

    private fun runLogic(runGeneration: Long) {
        val stepNs = 16_666_667L
        var previous = System.nanoTime()
        var accumulator = 0L
        while (isCurrentRun(runGeneration)) {
            val now = System.nanoTime()
            accumulator += (now - previous).coerceIn(0L, stepNs * 10)
            previous = now
            var steps = 0
            while (accumulator >= stepNs && steps < MAX_CATCH_UP_STEPS && isCurrentRun(runGeneration)) {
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

    private fun runRender(runGeneration: Long) {
        val frameNs = 16_666_667L
        while (isCurrentRun(runGeneration)) {
            val started = System.nanoTime()
            var canvas: Canvas? = null
            try {
                canvas = holder.lockCanvas()
                if (canvas != null && isCurrentRun(runGeneration)) render(canvas)
            } catch (t: Throwable) {
                if (isCurrentRun(runGeneration)) android.util.Log.e(TAG, "Render loop failed", t)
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

    private fun isCurrentRun(runGeneration: Long): Boolean =
        running.get() && generation.get() == runGeneration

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
