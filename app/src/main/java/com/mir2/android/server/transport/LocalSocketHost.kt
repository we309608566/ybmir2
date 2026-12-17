package com.mir2.android.server.transport

import android.net.LocalServerSocket
import android.net.LocalSocket
import android.net.LocalSocketAddress
import android.os.Process
import android.util.Log
import com.mir2.core.security.OneTimeTicketAuthority
import com.mir2.core.transport.ByteStreamConnection
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.security.SecureRandom
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Same-process local transport endpoint with per-start abstract socket naming.
 * Each peer must match this app's UID and consume a live one-time ticket.
 * Authenticated streams are transferred to a non-blocking dispatcher callback.
 */
class LocalSocketHost(
    private val tickets: OneTimeTicketAuthority = OneTimeTicketAuthority(),
    private val onAuthenticatedConnection: (ByteStreamConnection) -> Unit = { it.close() }
) : AutoCloseable {
    private val running = AtomicBoolean(false)
    private val closed = AtomicBoolean(false)
    private val clients = ConcurrentHashMap.newKeySet<LocalSocket>()
    private val pendingSockets = ConcurrentHashMap.newKeySet<LocalSocket>()
    private val handshakeWorkers = ThreadPoolExecutor(
        HANDSHAKE_THREADS,
        HANDSHAKE_THREADS,
        0L,
        TimeUnit.MILLISECONDS,
        ArrayBlockingQueue(HANDSHAKE_QUEUE_CAPACITY),
        { task -> Thread(task, "Mir2LocalSocketHandshake").apply { isDaemon = true } },
        ThreadPoolExecutor.AbortPolicy()
    )
    @Volatile private var server: LocalServerSocket? = null
    @Volatile private var acceptThread: Thread? = null
    @Volatile private var socketName: String? = null

    @Synchronized
    fun start() {
        check(!closed.get()) { "local socket host is closed and cannot be restarted" }
        check(running.compareAndSet(false, true)) { "local socket host already started" }
        var listener: LocalServerSocket? = null
        try {
            val name = newSocketName()
            val activeListener = LocalServerSocket(name)
            listener = activeListener
            socketName = name
            server = activeListener
            acceptThread = Thread({ acceptLoop(activeListener) }, "Mir2LocalSocketAccept").apply {
                isDaemon = true
                start()
            }
            Log.i(TAG, "LOCAL_SOCKET_LISTENING")
        } catch (error: Throwable) {
            running.set(false)
            closed.set(true)
            try { listener?.close() } catch (_: IOException) { }
            server = null
            socketName = null
            handshakeWorkers.shutdownNow()
            throw error
        }
    }

    fun isRunning(): Boolean = running.get()

    /** Creates a persistent authenticated local client connection. */
    fun connectClient(): LocalSocket {
        check(running.get()) { "local socket host is not running" }
        val name = checkNotNull(socketName)
        val ticket = tickets.issue()
        val ticketBytes = ticket.toByteArray(Charsets.US_ASCII)
        val socket = LocalSocket()
        try {
            socket.connect(LocalSocketAddress(name, LocalSocketAddress.Namespace.ABSTRACT))
            socket.setSoTimeout(HANDSHAKE_TIMEOUT_MILLIS)
            DataOutputStream(socket.outputStream).apply {
                writeByte(ticketBytes.size)
                write(ticketBytes)
                flush()
            }
            ticketBytes.fill(0)
            val accepted = DataInputStream(socket.inputStream).readUnsignedByte() == ACCEPTED
            check(accepted) { "local socket authentication rejected" }
            socket.setSoTimeout(0)
            return socket
        } catch (error: Throwable) {
            ticketBytes.fill(0)
            try { socket.close() } catch (_: IOException) { }
            throw error
        }
    }

    private fun acceptLoop(listener: LocalServerSocket) {
        try {
            while (running.get()) {
                val peer = try {
                    listener.accept()
                } catch (error: IOException) {
                    if (running.get()) Log.e(TAG, "LOCAL_SOCKET_ACCEPT_FAILED", error)
                    break
                }
                synchronized(this) {
                    if (!running.get()) {
                        try { peer.close() } catch (_: IOException) { }
                        return
                    }
                    pendingSockets.add(peer)
                }
                try {
                    handshakeWorkers.execute { authenticate(peer) }
                } catch (_: RejectedExecutionException) {
                    pendingSockets.remove(peer)
                    Log.w(TAG, "LOCAL_SOCKET_HANDSHAKE_QUEUE_FULL")
                    try { peer.close() } catch (_: IOException) { }
                }
            }
        } finally {
            // An unexpected listener failure must not leave isRunning() true with no accept loop.
            if (running.get()) {
                Log.e(TAG, "LOCAL_SOCKET_ACCEPT_LOOP_TERMINATED_UNEXPECTEDLY")
                close()
            }
        }
    }

    private fun authenticate(socket: LocalSocket) {
        try {
            socket.setSoTimeout(HANDSHAKE_TIMEOUT_MILLIS)
            val credentials = socket.peerCredentials
            if (credentials.uid != Process.myUid()) {
                Log.w(TAG, "LOCAL_SOCKET_PEER_REJECTED uid=${credentials.uid}")
                rejectAndClose(socket)
                return
            }

            val input = DataInputStream(socket.inputStream)
            val length = input.readUnsignedByte()
            if (length !in MIN_TICKET_LENGTH..MAX_TICKET_LENGTH) {
                rejectAndClose(socket)
                return
            }
            val bytes = ByteArray(length)
            input.readFully(bytes)
            val ticket = String(bytes, Charsets.US_ASCII)
            bytes.fill(0)

            if (!tickets.consume(ticket)) {
                Log.w(TAG, "LOCAL_SOCKET_TICKET_REJECTED")
                rejectAndClose(socket)
                return
            }

            DataOutputStream(socket.outputStream).apply {
                writeByte(ACCEPTED)
                flush()
            }
            socket.setSoTimeout(0)
            synchronized(this) {
                if (!running.get()) {
                    try { socket.close() } catch (_: IOException) { }
                    return
                }
                clients.add(socket)
            }

            val connection = LocalSocketByteStreamConnection(socket) {
                clients.remove(socket)
            }
            try {
                // The callback must only enqueue/dispatch; blocking stream IO belongs to session workers.
                onAuthenticatedConnection(connection)
                Log.i(TAG, "LOCAL_SOCKET_CLIENT_AUTHENTICATED uid=${credentials.uid}")
            } catch (dispatchError: Throwable) {
                Log.e(TAG, "LOCAL_SOCKET_SESSION_DISPATCH_FAILED", dispatchError)
                connection.close()
            }
        } catch (error: Exception) {
            Log.w(TAG, "LOCAL_SOCKET_HANDSHAKE_FAILED", error)
            try { socket.close() } catch (_: IOException) { }
            clients.remove(socket)
        } finally {
            pendingSockets.remove(socket)
        }
    }

    private fun rejectAndClose(socket: LocalSocket) {
        try { DataOutputStream(socket.outputStream).writeByte(REJECTED) } catch (_: IOException) { }
        try { socket.close() } catch (_: IOException) { }
    }

    @Synchronized
    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        running.set(false)
        tickets.clear()
        pendingSockets.forEach { try { it.close() } catch (_: IOException) { } }
        pendingSockets.clear()
        clients.forEach { try { it.close() } catch (_: IOException) { } }
        clients.clear()
        try { server?.close() } catch (_: IOException) { }
        server = null
        socketName = null
        acceptThread?.interrupt()
        acceptThread = null
        handshakeWorkers.shutdownNow()
        Log.i(TAG, "LOCAL_SOCKET_STOPPED")
    }

    private fun newSocketName(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        val suffix = bytes.joinToString("") { "%02x".format(it) }
        bytes.fill(0)
        return "mir2_${suffix}"
    }

    companion object {
        private const val TAG = "Mir2LocalSocket"
        private const val ACCEPTED = 1
        private const val REJECTED = 0
        private const val MIN_TICKET_LENGTH = 40
        private const val MAX_TICKET_LENGTH = 64
        private const val HANDSHAKE_TIMEOUT_MILLIS = 3_000
        private const val HANDSHAKE_THREADS = 2
        private const val HANDSHAKE_QUEUE_CAPACITY = 16
    }
}

private class LocalSocketByteStreamConnection(
    private val socket: LocalSocket,
    private val onClose: () -> Unit
) : ByteStreamConnection {
    private val closed = AtomicBoolean(false)

    override val input get() = socket.inputStream
    override val output get() = socket.outputStream
    override val isOpen get() = !closed.get() && socket.isConnected && !socket.isClosed

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        try { socket.close() } finally { onClose() }
    }
}
