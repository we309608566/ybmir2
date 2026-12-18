package com.mir2.server

import com.mir2.shared.Protocol
import java.net.InetSocketAddress
import java.nio.ByteBuffer
import java.nio.channels.ServerSocketChannel
import java.nio.channels.SocketChannel

fun main() {
    val db = Db()
    val resourceRoots = sequenceOf(
        java.io.File("mir2"),
        java.io.File("../mir2"),
        java.io.File("/storage/emulated/0/mir2")
    )
    val mapFile = resourceRoots.mapNotNull { root ->
        val mapDirectory = root.listFiles()?.firstOrNull {
            it.isDirectory && it.name.equals("map", ignoreCase = true)
        }
        mapDirectory?.walkTopDown()?.firstOrNull {
            it.isFile && it.name.equals("0.map", ignoreCase = true)
        }
    }.firstOrNull() ?: java.io.File("mir2/map/0.map")
    val collisionMap = requireNotNull(CollisionMap.load(mapFile)) { "Required local map file missing or invalid: ${mapFile.absolutePath}" }
    val world = World(db, collisionMap)
    val gate = Gate(world)
    val server = ServerSocketChannel.open()
    server.bind(InetSocketAddress("0.0.0.0", Protocol.DEFAULT_PORT))
    println("Mir2Server listening on 0.0.0.0:${Protocol.DEFAULT_PORT}")
    Runtime.getRuntime().addShutdownHook(Thread {
        try { server.close() } catch (_: Throwable) { }
        try { db.close() } catch (_: Throwable) { }
    })
    while (true) {
        val client = server.accept()
        Thread({ handle(client, gate, world) }, "mir2-gate-${client.remoteAddress}").start()
    }
}

private fun handle(client: SocketChannel, gate: Gate, world: World) {
    val sessionId = client.remoteAddress.toString()
    val session = world.session(sessionId)
    world.attach(sessionId, client)
    try {
        client.use { channel ->
            val header = ByteBuffer.allocate(Protocol.HEADER_SIZE)
            while (channel.isOpen) {
                header.clear()
                if (!readFully(channel, header)) return
                val (length, commandId, sequence) = Protocol.decodeHeader(header.array())
                val payload = ByteBuffer.allocate(length - Protocol.HEADER_SIZE)
                if (!readFully(channel, payload)) return
                val command = Protocol.Command.fromId(commandId)
                if (command == null) {
                    System.err.println("Unknown command id=$commandId sequence=$sequence from=${channel.remoteAddress}")
                    return
                }
                try {
                    gate.handle(channel, session, Protocol.Frame(command, sequence, payload.array()))
                } catch (t: Throwable) {
                    System.err.println("Gate handler failed command=$command sequence=$sequence from=${channel.remoteAddress}: ${t.message}")
                    t.printStackTrace()
                }
            }
        }
    } finally {
        world.detach(sessionId)
    }
}

private fun readFully(channel: SocketChannel, buffer: ByteBuffer): Boolean {
    while (buffer.hasRemaining()) {
        val n = channel.read(buffer)
        if (n < 0) return false
    }
    return true
}
