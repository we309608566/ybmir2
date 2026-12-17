package com.mir2.core.storage

import java.util.concurrent.Callable
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SerialDatabaseExecutorTest {
    @Test
    fun executesCommandsFifoOnExactlyOneWorker() {
        val executor = SerialDatabaseExecutor(queueCapacity = 8, threadName = "TestDBWriter")
        val active = AtomicInteger(0)
        val maximumActive = AtomicInteger(0)
        val order = CopyOnWriteArrayList<Int>()
        try {
            val futures = (1..5).map { value ->
                executor.submit(Callable {
                    executor.assertWorkerThread()
                    val current = active.incrementAndGet()
                    maximumActive.updateAndGet { old -> maxOf(old, current) }
                    Thread.sleep(5)
                    order += value
                    active.decrementAndGet()
                    value
                })
            }
            assertEquals(listOf(1, 2, 3, 4, 5), futures.map { it.get(2, TimeUnit.SECONDS) })
            assertEquals(listOf(1, 2, 3, 4, 5), order.toList())
            assertEquals(1, maximumActive.get())
        } finally {
            executor.close()
            assertTrue(executor.awaitTermination(2, TimeUnit.SECONDS))
        }
    }

    @Test
    fun reportsQueueSaturationWithoutBlockingProducer() {
        val executor = SerialDatabaseExecutor(queueCapacity = 1, threadName = "TestDBWriter")
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        try {
            val running = executor.submit(Callable {
                started.countDown()
                check(release.await(2, TimeUnit.SECONDS))
                1
            })
            assertTrue(started.await(2, TimeUnit.SECONDS))
            val queued = executor.submit(Callable { 2 })
            val rejected = executor.submit(Callable { 3 })

            val failure = try {
                rejected.get(1, TimeUnit.SECONDS)
                null
            } catch (error: ExecutionException) {
                error.cause
            }
            assertTrue(failure is DatabaseQueueFullException)

            release.countDown()
            assertEquals(1, running.get(2, TimeUnit.SECONDS))
            assertEquals(2, queued.get(2, TimeUnit.SECONDS))
        } finally {
            release.countDown()
            executor.close()
            assertTrue(executor.awaitTermination(2, TimeUnit.SECONDS))
        }
    }

    @Test
    fun commandFailureDoesNotStopFollowingCommands() {
        val executor = SerialDatabaseExecutor(queueCapacity = 2, threadName = "TestDBWriter")
        try {
            val failed = executor.submit<Int>(Callable { throw IllegalArgumentException("bad command") })
            val succeeded = executor.submit(Callable { 42 })

            val cause = try {
                failed.get(2, TimeUnit.SECONDS)
                null
            } catch (error: ExecutionException) {
                error.cause
            }
            assertTrue(cause is IllegalArgumentException)
            assertEquals(42, succeeded.get(2, TimeUnit.SECONDS))
        } finally {
            executor.close()
            assertTrue(executor.awaitTermination(2, TimeUnit.SECONDS))
        }
    }

    @Test
    fun closeDrainsAcceptedWorkAndRejectsNewCommands() {
        val executor = SerialDatabaseExecutor(queueCapacity = 2, threadName = "TestDBWriter")
        val accepted = executor.submit(Callable { 9 })
        executor.close()

        val rejected = executor.submit(Callable { 10 })
        val cause = try {
            rejected.get(1, TimeUnit.SECONDS)
            null
        } catch (error: ExecutionException) {
            error.cause
        }
        assertTrue(cause is DatabaseExecutorClosedException)
        assertEquals(9, accepted.get(2, TimeUnit.SECONDS))
        assertTrue(executor.awaitTermination(2, TimeUnit.SECONDS))
    }
}
