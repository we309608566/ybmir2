package com.mir2.core.transport

import java.io.IOException
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Owns one full-duplex stream with independent blocking reader and writer workers.
 * Bytes are delivered exactly as read; read chunk boundaries are NOT protocol messages.
 */
class ByteStreamSession(
    private val connection: ByteStreamConnection,
    outboundCapacity: Int,
    private val onBytesReceived: (ByteArray) -> Unit,
    private val onClosed: (Throwable?) -> Unit = {}
) : AutoCloseable {
    private val running = AtomicBoolean(false)
    private val started = AtomicBoolean(false)
    private val terminated = AtomicBoolean(false)
    private val closeNotified = AtomicBoolean(false)
    private val outbound = ArrayBlockingQueue<OutboundBytes>(outboundCapacity)
    private val reader = Thread(::readLoop, "Mir2TransportReader").apply { isDaemon = true }
    private val writer = Thread(::writeLoop, "Mir2TransportWriter").apply { isDaemon = true }

    init {
        require(outboundCapacity > 0) { "outboundCapacity must be positive" }
    }

    fun start() {
        check(!terminated.get()) { "session is closed" }
        check(started.compareAndSet(false, true)) { "session already started" }
        check(running.compareAndSet(false, true)) { "session cannot be started" }
        reader.start()
        writer.start()
    }

    fun send(bytes: ByteArray): OutboundOfferResult {
        if (!running.get()) return OutboundOfferResult.CLOSED
        return if (outbound.offer(OutboundBytes(bytes))) {
            OutboundOfferResult.ACCEPTED
        } else {
            OutboundOfferResult.FULL
        }
    }

    val isRunning: Boolean
        get() = running.get() && connection.isOpen

    private fun readLoop() {
        val buffer = ByteArray(DEFAULT_READ_BUFFER_SIZE)
        var failure: Throwable? = null
        try {
            while (running.get()) {
                val count = connection.input.read(buffer)
                if (count < 0) break
                if (count == 0) continue
                onBytesReceived(buffer.copyOf(count))
            }
        } catch (error: Throwable) {
            if (running.get() && error !is InterruptedException) failure = error
        } finally {
            terminate(failure)
        }
    }

    private fun writeLoop() {
        var failure: Throwable? = null
        try {
            while (running.get()) {
                val next = outbound.poll(QUEUE_POLL_MILLIS, TimeUnit.MILLISECONDS) ?: continue
                connection.output.write(next.copyToByteArray())
                connection.output.flush()
            }
        } catch (error: Throwable) {
            if (running.get() && error !is InterruptedException) failure = error
        } finally {
            terminate(failure)
        }
    }

    private fun terminate(cause: Throwable?) {
        if (!terminated.compareAndSet(false, true)) return
        running.set(false)
        outbound.clear()
        val reported = try {
            connection.close()
            cause
        } catch (closeError: IOException) {
            cause ?: closeError
        }
        onCloseOnce(reported)
    }

    private fun onCloseOnce(cause: Throwable?) {
        if (closeNotified.compareAndSet(false, true)) onClosed(cause)
    }

    override fun close() {
        terminate(null)
        reader.interrupt()
        writer.interrupt()
    }

    companion object {
        private const val DEFAULT_READ_BUFFER_SIZE = 8192
        private const val QUEUE_POLL_MILLIS = 100L
    }
}
