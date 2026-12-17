package com.mir2.server

import java.util.concurrent.ConcurrentHashMap
import java.nio.ByteBuffer
import java.nio.channels.SocketChannel
import com.mir2.shared.Protocol
import com.mir2.shared.MovementCodec
import com.mir2.shared.MovementCodec

class World(private val db: Db, private val collisionMap: CollisionMap? = null) {
    data class Session(var account: String? = null, var character: Db.Character? = null)
    private val sessions = ConcurrentHashMap<String, Session>()
    private val connections = ConcurrentHashMap<String, SocketChannel>()

    fun attach(id: String, channel: SocketChannel) { connections[id] = channel }
    fun detach(id: String) { connections.remove(id); sessions.remove(id) }

    fun broadcastChat(sequence: Int, payload: ByteArray) {
        broadcast(Protocol.Frame(Protocol.Command.CHAT, sequence, payload))
    }

    private fun broadcast(frame: Protocol.Frame) {
        val bytes = Protocol.encode(frame)
        connections.values.forEach { channel ->
            try {
                synchronized(channel) {
                    val buffer = ByteBuffer.wrap(bytes)
                    while (buffer.hasRemaining() && channel.isOpen) channel.write(buffer)
                }
            } catch (_: Throwable) { /* disconnected peer is removed by its gate thread */ }
        }
    }

    fun broadcastMove(sequence: Int, x: Int, y: Int) {
        val bytes = Protocol.encode(Protocol.Frame(Protocol.Command.MOVE, sequence, MovementCodec.encodePosition(MovementCodec.Position(x, y))))
        connections.values.forEach { channel ->
            try {
                synchronized(channel) {
                    val buffer = ByteBuffer.wrap(bytes)
                    while (buffer.hasRemaining() && channel.isOpen) channel.write(buffer)
                }
            } catch (_: Throwable) { /* disconnected peer is removed by its gate thread */ }
        }
    }

    fun session(id: String) = sessions.computeIfAbsent(id) { Session() }
    fun login(session: Session, account: String, password: String): Boolean {
        if (!db.authenticate(account, password)) return false
        session.account = account
        return true
    }
    fun selectCharacter(session: Session): Db.Character? {
        val account = session.account ?: return null
        return db.character(account).also { session.character = it }
    }
    fun move(session: Session, x: Int, y: Int, running: Boolean): Db.Character? {
        val character = session.character ?: return null
        val nx = x.coerceIn(0, 255)
        val ny = y.coerceIn(0, 255)
        val maxStep = if (running) 2 else 1
        if (kotlin.math.abs(nx - character.x) > maxStep || kotlin.math.abs(ny - character.y) > maxStep) return null
        if (collisionMap != null && !collisionMap.isWalkable(nx, ny)) return null
        db.updatePosition(character.name, nx, ny)
        return character.copy(x = nx, y = ny).also { session.character = it }
    }
}
