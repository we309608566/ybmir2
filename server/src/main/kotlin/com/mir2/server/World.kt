package com.mir2.server

import java.util.concurrent.ConcurrentHashMap
import java.nio.ByteBuffer
import java.nio.channels.SocketChannel
import com.mir2.shared.Protocol
import com.mir2.shared.MovementCodec

class World(private val db: Db, private val collisionMap: CollisionMap? = null) {
    data class Session(
        @Volatile var account: String? = null,
        @Volatile var character: Db.Character? = null,
        @Volatile var lastMoveNanos: Long = 0L,
        @Volatile var inGame: Boolean = false
    )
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

    fun sendMove(channel: SocketChannel, sequence: Int, x: Int, y: Int) {
        val bytes = Protocol.encode(
            Protocol.Frame(Protocol.Command.MOVE, sequence, MovementCodec.encodePosition(MovementCodec.Position(x, y)))
        )
        synchronized(channel) {
            val buffer = ByteBuffer.wrap(bytes)
            while (buffer.hasRemaining() && channel.isOpen) channel.write(buffer)
        }
    }

    fun session(id: String) = sessions.computeIfAbsent(id) { Session() }
    fun registerAccount(account: String, password: String): Boolean = db.registerAccount(account, password)
    fun changePassword(account: String, oldPassword: String, newPassword: String): Boolean =
        db.changePassword(account, oldPassword, newPassword)
    fun createCharacter(session: Session, name: String, job: String, gender: String = "男"): Db.Character? {
        val account = session.account ?: return null
        if (!db.createCharacter(account, name, job, gender)) return null
        return db.character(account, name)?.also {
            session.character = it
            session.lastMoveNanos = 0L
            session.inGame = false
        }
    }
    fun deleteCharacter(session: Session, name: String): Db.Character? {
        val account = session.account ?: return null
        if (!db.deleteCharacter(account, name)) return null
        session.character = null
        session.lastMoveNanos = 0L
        session.inGame = false
        return db.character(account)?.also { session.character = it }
    }

    fun login(session: Session, account: String, password: String): Boolean {
        session.account = null
        session.character = null
        session.lastMoveNanos = 0L
        session.inGame = false
        if (!db.authenticate(account, password)) return false
        session.account = account
        return true
    }
    fun characters(session: Session): List<Db.Character> {
        val account = session.account ?: return emptyList()
        return db.characters(account)
    }
    fun selectCharacter(session: Session): Db.Character? {
        val account = session.account ?: return null
        session.lastMoveNanos = 0L
        session.inGame = false
        return db.character(account).also { session.character = it }
    }
    fun selectCharacter(session: Session, name: String): Db.Character? {
        val account = session.account ?: return null
        val selected = db.character(account, name) ?: return null
        session.lastMoveNanos = 0L
        session.inGame = false
        session.character = selected
        return selected
    }
    fun enterMap(session: Session): Db.Character? {
        val character = session.character ?: return null
        session.inGame = true
        return character
    }
    private fun isOccupied(session: Session, mapId: Int, x: Int, y: Int): Boolean =
        sessions.values.any { other ->
            other !== session && other.inGame && other.character?.let {
                it.mapId == mapId && it.x == x && it.y == y
            } == true
        }

    private fun canTraverse(session: Session, mapId: Int, fromX: Int, fromY: Int, toX: Int, toY: Int): Boolean {
        val map = collisionMap
        var x = fromX
        var y = fromY
        val dx = kotlin.math.abs(toX - fromX)
        val dy = kotlin.math.abs(toY - fromY)
        val stepX = if (fromX < toX) 1 else -1
        val stepY = if (fromY < toY) 1 else -1
        var error = dx - dy
        while (x != toX || y != toY) {
            val oldX = x
            val oldY = y
            val doubledError = error * 2
            if (doubledError > -dy) {
                error -= dy
                x += stepX
            }
            if (doubledError < dx) {
                error += dx
                y += stepY
            }
            // A diagonal step may not cut through a blocked or occupied corner.
            if (x != oldX && y != oldY) {
                if ((map != null && (!map.isPassable(x, oldY) || !map.isDoorAreaOpen(x, oldY) ||
                    !map.isPassable(oldX, y) || !map.isDoorAreaOpen(oldX, y))) ||
                    isOccupied(session, mapId, x, oldY) || isOccupied(session, mapId, oldX, y)) return false
            }
            if ((map != null && (!map.isPassable(x, y) || !map.isDoorAreaOpen(x, y))) || isOccupied(session, mapId, x, y)) return false
        }
        return true
    }

    @Synchronized
    fun move(session: Session, direction: Int, x: Int, y: Int, running: Boolean): Db.Character? {
        if (!session.inGame) return null
        val character = session.character ?: return null
        val maxX = (collisionMap?.width?.minus(1) ?: 255).coerceAtLeast(0)
        val maxY = (collisionMap?.height?.minus(1) ?: 255).coerceAtLeast(0)
        if (x !in 0..maxX || y !in 0..maxY) return null
        val nx = x
        val ny = y
        val dx = nx - character.x
        val dy = ny - character.y
        val maxStep = if (running) 2 else 1
        if (kotlin.math.abs(dx) > maxStep || kotlin.math.abs(dy) > maxStep) return null
        if (dx != 0 || dy != 0) {
            run {
                if (direction !in 0..7) return null
                val directionSigns = arrayOf(
                    0 to -1, 1 to -1, 1 to 0, 1 to 1,
                    0 to 1, -1 to 1, -1 to 0, -1 to -1
                )[direction]
                if ((dx.compareTo(0) != 0 && dx.compareTo(0) != directionSigns.first) ||
                    (dy.compareTo(0) != 0 && dy.compareTo(0) != directionSigns.second) ||
                    (directionSigns.first == 0 && dx != 0) ||
                    (directionSigns.second == 0 && dy != 0)) return null
            }
        }
        if (!canTraverse(session, character.mapId, character.x, character.y, nx, ny)) return null
        if (nx != character.x || ny != character.y) {
            val now = System.nanoTime()
            val minInterval = if (running) 175_000_000L else 350_000_000L
            if (session.lastMoveNanos != 0L && now - session.lastMoveNanos < minInterval) return null
            db.updatePosition(character.name, nx, ny)
            session.lastMoveNanos = now
        }
        return character.copy(x = nx, y = ny).also { session.character = it }
    }
}
