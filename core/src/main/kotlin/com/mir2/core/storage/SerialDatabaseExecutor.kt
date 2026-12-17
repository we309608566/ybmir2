package com.mir2.core.storage

import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.Callable
import java.util.concurrent.CompletableFuture
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadFactory
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * Bounded single-writer execution lane for database commands.
 *
 * Commands are FIFO and never execute concurrently. Callers submit work without
 * blocking the World Tick or UI thread; queue saturation is reported explicitly.
 * The executor owns no database connection and therefore cannot invent a schema.
 */
class SerialDatabaseExecutor(
    queueCapacity: Int,
    threadName: String
) : AutoCloseable {
    private val closed = AtomicBoolean(false)
    private val workerThread = AtomicReference<Thread?>(null)
    private val executor: ThreadPoolExecutor

    init {
        require(queueCapacity > 0) { "queueCapacity must be positive" }
        require(threadName.isNotBlank()) { "threadName must not be blank" }

        val factory = ThreadFactory { task ->
            Thread(task, threadName).apply {
                isDaemon = true
                workerThread.set(this)
            }
        }
        executor = ThreadPoolExecutor(
            1,
            1,
            0L,
            TimeUnit.MILLISECONDS,
            ArrayBlockingQueue(queueCapacity),
            factory,
            ThreadPoolExecutor.AbortPolicy()
        )
    }

    fun <T> submit(command: Callable<T>): CompletableFuture<T> {
        val result = CompletableFuture<T>()
        if (closed.get()) {
            result.completeExceptionally(DatabaseExecutorClosedException())
            return result
        }

        try {
            executor.execute {
                try {
                    result.complete(command.call())
                } catch (failure: Throwable) {
                    result.completeExceptionally(failure)
                }
            }
        } catch (_: RejectedExecutionException) {
            val failure = if (closed.get()) {
                DatabaseExecutorClosedException()
            } else {
                DatabaseQueueFullException()
            }
            result.completeExceptionally(failure)
        }
        return result
    }

    /** Must be called by code that is expected to run only on the DB writer. */
    fun assertWorkerThread() {
        check(Thread.currentThread() === workerThread.get()) {
            "database operation executed outside the single-writer thread"
        }
    }

    fun queuedTaskCount(): Int = executor.queue.size

    fun isShutdown(): Boolean = closed.get()

    /** Stops accepting commands and drains already accepted commands in FIFO order. */
    override fun close() {
        if (closed.compareAndSet(false, true)) executor.shutdown()
    }

    fun awaitTermination(timeout: Long, unit: TimeUnit): Boolean {
        require(timeout >= 0L) { "timeout must not be negative" }
        check(Thread.currentThread() !== workerThread.get()) {
            "database writer cannot await its own termination"
        }
        return executor.awaitTermination(timeout, unit)
    }
}

class DatabaseQueueFullException :
    IllegalStateException("database command queue is full")

class DatabaseExecutorClosedException :
    IllegalStateException("database command executor is closed")
