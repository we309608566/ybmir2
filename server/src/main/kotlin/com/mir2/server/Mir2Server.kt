package com.mir2.server

import com.mir2.shared.Protocol
import java.net.InetSocketAddress
import java.nio.ByteBuffer
import java.nio.channels.ServerSocketChannel
import java.nio.channels.SocketChannel

fun main() {
    val server = ServerSocketChannel.open()
    server.bind(InetSocketAddress("0.0.0.0", Protocol.DEFAULT_PORT))
    println("Mir2Server listening on 0.0.0.0:${Protocol.DEFAULT_PORT}")
    while (true) {
        val client = server.accept()
        Thread({ handle(client) }, "mir2-gate-${client.remoteAddress}").start()
    }
}

private fun handle(client: SocketChannel) {
    client.use { channel ->
        val header = ByteBuffer.allocate(Protocol.HEADER_SIZE)
        while (channel.isOpen) {
            header.clear()
            if (!readFully(channel, header)) return
            val bytes = header.array()
            val (length, commandId, sequence) = Protocol.decodeHeader(bytes)
            val payload = ByteBuffer.allocate(length - Protocol.HEADER_SIZE)
            if (!readFully(channel, payload)) return
            val command = Protocol.Command.fromId(commandId)
            if (command == null) {
                System.err.println("Unknown command id=$commandId sequence=$sequence from=${channel.remoteAddress}")
                return
            }
            println("Received $command sequence=$sequence bytes=${payload.capacity()}")
            // Business handlers are added with the login/world milestone.
        }
    }
}

private fun readFully(channel: SocketChannel, buffer: ByteBuffer): Boolean {
    while (buffer.hasRemaining()) {
        val n = channel.read(buffer)
        if (n < 0) return false
        if (n == 0) Thread.yield()
    }
    return true
}
