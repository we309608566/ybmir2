package com.mir2.net

import android.util.Log
import com.mir2.shared.Protocol
import java.io.Closeable
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.nio.ByteBuffer
import java.nio.channels.SelectionKey
import java.nio.channels.Selector
import java.nio.channels.SocketChannel
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.CancellationException

class GateClient(
    private val host: String = "10.0.2.2",
    private val port: Int = Protocol.DEFAULT_PORT,
    private val onFrame: (Protocol.Frame) -> Unit,
    private val onError: (Throwable) -> Unit
) : Closeable {
    private val open = AtomicBoolean(false)
    private val sequence = AtomicInteger(1)
    private val generation = AtomicLong(0)
    private val outbound = ConcurrentLinkedQueue<ByteBuffer>()
    private val connectCallbacks = ConcurrentLinkedQueue<() -> Unit>()
    private val lifecycleLock = Any()
    @Volatile private var channel: SocketChannel? = null
    @Volatile private var connected: Boolean = false
    @Volatile private var selector: Selector? = null
    @Volatile private var selectionKey: SelectionKey? = null

    fun connect(onConnected: () -> Unit = {}) {
        var connectionGeneration = 0L
        synchronized(lifecycleLock) {
            connectCallbacks.add(onConnected)
            if (!open.compareAndSet(false, true)) {
                if (connected) dispatchConnectCallbacks(generation.get())
                return
            }
            connectionGeneration = generation.incrementAndGet()
        }
        Thread({
            var connectionError: Throwable? = null
            try {
                Selector.open().use { sel ->
                    synchronized(lifecycleLock) {
                        if (!open.get() || generation.get() != connectionGeneration) {
                            throw CancellationException("Gate connection superseded")
                        }
                        selector = sel
                    }
                    SocketChannel.open().use { socket ->
                        synchronized(lifecycleLock) {
                            if (!open.get() || generation.get() != connectionGeneration) {
                                throw CancellationException("Gate connection superseded")
                            }
                            channel = socket
                        }
                        socket.configureBlocking(false)
                        socket.socket().tcpNoDelay = true
                        val connectStartedNanos = System.nanoTime()
                        val connectedImmediately = socket.connect(InetSocketAddress(host, port))
                        val initialOps = if (connectedImmediately) SelectionKey.OP_READ else SelectionKey.OP_CONNECT
                        val key = socket.register(sel, initialOps)
                        synchronized(lifecycleLock) {
                            if (!open.get() || generation.get() != connectionGeneration) {
                                throw CancellationException("Gate connection superseded")
                            }
                            selectionKey = key
                        }
                        val incoming = ByteBuffer.allocate(131072)
                        var connectedCallbackSent = connectedImmediately
                        var lastPingNanos = System.nanoTime()
                        if (connectedImmediately) {
                            synchronized(lifecycleLock) {
                                if (!open.get() || generation.get() != connectionGeneration) {
                                    throw CancellationException("Gate connection superseded")
                                }
                                connected = true
                            }
                            dispatchConnectCallbacks(connectionGeneration)
                        }

                        while (open.get() && generation.get() == connectionGeneration) {
                            sel.select(500)
                            val iterator = sel.selectedKeys().iterator()
                            while (iterator.hasNext()) {
                                val selected = iterator.next()
                                iterator.remove()
                                if (!selected.isValid) continue
                                val sc = selected.channel() as SocketChannel
                                if (selected.isConnectable) {
                                    if (sc.finishConnect()) {
                                        selected.interestOps(SelectionKey.OP_READ)
                                        if (!connectedCallbackSent) {
                                            synchronized(lifecycleLock) {
                                                if (!open.get() || generation.get() != connectionGeneration) {
                                                    throw CancellationException("Gate connection superseded")
                                                }
                                                connectedCallbackSent = true
                                                connected = true
                                            }
                                            dispatchConnectCallbacks(connectionGeneration)
                                        }
                                    }
                                }
                                if (selected.isReadable) {
                                    val count = sc.read(incoming)
                                    if (count < 0) throw IllegalStateException("Gate server closed the connection")
                                    if (count > 0) dispatchFrames(incoming)
                                }
                                if (selected.isWritable) flushOutbound(sc, selected)
                            }
                            val now = System.nanoTime()
                            if (!connectedCallbackSent && now - connectStartedNanos > 10_000_000_000L) {
                                throw SocketTimeoutException("Gate connect timed out host=$host port=$port")
                            }
                            if (connectedCallbackSent && now - lastPingNanos >= 15_000_000_000L) {
                                outbound.add(ByteBuffer.wrap(Protocol.encode(Protocol.Frame(
                                    Protocol.Command.PING,
                                    sequence.getAndIncrement() and 0xffff,
                                    byteArrayOf()
                                ))))
                                lastPingNanos = now
                            }
                            if (outbound.isNotEmpty() && key.isValid && socket.isConnected) {
                                key.interestOps(key.interestOps() or SelectionKey.OP_WRITE or SelectionKey.OP_READ)
                            }
                        }
                    }
                }
            } catch (t: Throwable) {
                if (open.get()) {
                    Log.e(TAG, "Gate connection failed host=$host port=$port", t)
                    connectionError = t
                }
            } finally {
                synchronized(lifecycleLock) {
                    if (generation.get() == connectionGeneration) {
                        connected = false
                        connectCallbacks.clear()
                        open.set(false)
                        try { channel?.close() } catch (_: Throwable) { }
                        try { selector?.close() } catch (_: Throwable) { }
                        channel = null
                        selector = null
                        selectionKey = null
                        outbound.clear()
                    }
                }
            }
            if (generation.get() == connectionGeneration) connectionError?.let(onError)
        }, "mir2-gate-client").start()
    }

    fun send(command: Protocol.Command, payload: ByteArray = byteArrayOf()) {
        synchronized(lifecycleLock) {
            check(open.get()) { "Gate is not connected" }
            val bytes = Protocol.encode(Protocol.Frame(command, sequence.getAndIncrement() and 0xffff, payload))
            outbound.add(ByteBuffer.wrap(bytes))
            selector?.wakeup()
            selectionKey?.let { key ->
                if (key.isValid && channel?.isConnected == true) {
                    try { key.interestOps(key.interestOps() or SelectionKey.OP_WRITE or SelectionKey.OP_READ) }
                    catch (t: Throwable) { Log.w(TAG, "Unable to schedule socket write", t) }
                }
            }
        }
    }

    override fun close() {
        synchronized(lifecycleLock) {
            generation.incrementAndGet()
            open.set(false)
            connected = false
            connectCallbacks.clear()
            selector?.wakeup()
            try { channel?.close() } catch (t: Throwable) { Log.w(TAG, "Close gate failed", t) }
            try { selector?.close() } catch (_: Throwable) { }
            channel = null
            selector = null
            selectionKey = null
            outbound.clear()
        }
    }

    private fun dispatchConnectCallbacks(expectedGeneration: Long) {
        synchronized(lifecycleLock) {
            if (!open.get() || generation.get() != expectedGeneration || !connected) return
            while (true) {
                val callback = connectCallbacks.poll() ?: break
                try {
                    callback()
                } catch (t: Throwable) {
                    // A consumer callback must not tear down the established socket
                    // or prevent later queued connection callbacks from running.
                    Log.e(TAG, "Gate connect callback failed", t)
                }
            }
        }
    }

    private fun flushOutbound(socket: SocketChannel, key: SelectionKey) {
        while (true) {
            val next = outbound.peek() ?: break
            socket.write(next)
            if (next.hasRemaining()) break
            outbound.poll()
        }
        if (outbound.isEmpty() && key.isValid) {
            key.interestOps(key.interestOps() and SelectionKey.OP_WRITE.inv())
        }
    }

    private fun dispatchFrames(buffer: ByteBuffer) {
        for (frame in Protocol.readAvailable(buffer)) {
            try {
                onFrame(frame)
            } catch (t: Throwable) {
                // Keep transport alive if one application-level frame handler fails;
                // subsequent frames in the same read must still be dispatched.
                Log.e(TAG, "Gate frame handler failed command=${frame.command}", t)
            }
        }
    }

    companion object { private const val TAG = "Mir2GateClient" }
}
