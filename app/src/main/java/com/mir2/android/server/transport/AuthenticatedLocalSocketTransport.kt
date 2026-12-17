package com.mir2.android.server.transport

import android.net.LocalSocket
import com.mir2.core.transport.ByteStreamConnection
import com.mir2.core.transport.ByteStreamTransport
import java.io.InputStream
import java.io.OutputStream

/**
 * Adapts the authenticated Android local socket endpoint to the core byte-stream API.
 * No game packet framing is added here.
 */
class AuthenticatedLocalSocketTransport(
    private val host: LocalSocketHost
) : ByteStreamTransport {
    override val isRunning: Boolean
        get() = host.isRunning()

    override fun connect(): ByteStreamConnection =
        LocalSocketByteStreamConnection(host.connectClient())
}

private class LocalSocketByteStreamConnection(
    private val socket: LocalSocket
) : ByteStreamConnection {
    override val input: InputStream
        get() = socket.inputStream

    override val output: OutputStream
        get() = socket.outputStream

    override val isOpen: Boolean
        get() = socket.isConnected && !socket.isClosed

    override fun close() {
        socket.close()
    }
}
