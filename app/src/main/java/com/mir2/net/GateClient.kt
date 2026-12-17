package com.mir2.net

import android.util.Log
import com.mir2.shared.Protocol
import java.io.Closeable
import java.net.InetSocketAddress
import java.nio.ByteBuffer
import java.nio.channels.SocketChannel
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class GateClient(
    private val host: String = "10.0.2.2",
    private val port: Int = Protocol.DEFAULT_PORT,
    private val onFrame: (Protocol.Frame) -> Unit,
    private val onError: (Throwable) -> Unit
) : Closeable {
    private val open = AtomicBoolean(false)
    private val sequence = AtomicInteger(1)
    @Volatile private var channel: SocketChannel? = null

    fun connect(onConnected: () -> Unit = {}) {
        if (!open.compareAndSet(false, true)) return
        Thread({
            try {
                val socket = SocketChannel.open()
                socket.configureBlocking(true)
                socket.socket().tcpNoDelay = true
                socket.connect(InetSocketAddress(host, port))
                channel = socket
                onConnected()
                while (open.get() && socket.isConnected) {
                    val header = ByteBuffer.allocate(Protocol.HEADER_SIZE)
                    if (!readFully(socket, header)) break
                    val (length, commandId, seq) = Protocol.decodeHeader(header.array())
                    val payloadBuffer = ByteBuffer.allocate(length - Protocol.HEADER_SIZE)
                    if (!readFully(socket, payloadBuffer)) break
                    val command = Protocol.Command.fromId(commandId)
                        ?: throw IllegalStateException("Unknown server command=$commandId")
                    onFrame(Protocol.Frame(command, seq, payloadBuffer.array()))
                }
            } catch (t: Throwable) {
                if (open.get()) {
                    Log.e(TAG, "Gate connection failed host=$host port=$port", t)
                    onError(t)
                }
            } finally {
                open.set(false)
                try { channel?.close() } catch (_: Throwable) { }
                channel = null
            }
        }, "mir2-gate-client").start()
    }

    @Synchronized
    fun send(command: Protocol.Command, payload: ByteArray = byteArrayOf()) {
        val socket = channel ?: throw IllegalStateException("Gate is not connected")
        val bytes = Protocol.encode(Protocol.Frame(command, sequence.getAndIncrement() and 0xffff, payload))
        val buffer = ByteBuffer.wrap(bytes)
        while (buffer.hasRemaining()) socket.write(buffer)
    }

    override fun close() {
        open.set(false)
        try { channel?.close() } catch (t: Throwable) { Log.w(TAG, "Close gate failed", t) }
        channel = null
    }

    private fun readFully(socket: SocketChannel, buffer: ByteBuffer): Boolean {
        while (buffer.hasRemaining()) {
            val n = socket.read(buffer)
            if (n < 0) return false
        }
        return true
    }

    companion object { private const val TAG = "Mir2GateClient" }
}
