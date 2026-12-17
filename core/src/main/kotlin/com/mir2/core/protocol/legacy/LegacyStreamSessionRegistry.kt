package com.mir2.core.protocol.legacy

import com.mir2.core.config.LegacySessionConfig
import com.mir2.core.security.TokenBucketRateLimiter
import com.mir2.core.transport.ByteStreamConnection
import com.mir2.core.transport.OutboundOfferResult
import java.util.concurrent.atomic.AtomicLong

/**
 * Owns classic Mir2 #...! sessions independently from the internal PacketFrame channel.
 * Capacity is reserved under lock; worker threads start and sockets close outside it.
 */
class LegacyStreamSessionRegistry(
    private val maxSessions: Int,
    private val sessionFactory: (
        ByteStreamConnection,
        onFrame: (LegacyFrame) -> Unit,
        onClosed: (Throwable?) -> Unit
    ) -> LegacyStreamSession,
    private val onFrame: (Long, LegacyFrame) -> Unit,
    private val onSessionClosed: (Long, Throwable?) -> Unit = { _, _ -> }
) : AutoCloseable {
    private val lock = Any()
    private val nextId = AtomicLong(1L)
    private val sessions = LinkedHashMap<Long, LegacyStreamSession>()
    private var closed = false

    init {
        require(maxSessions > 0) { "maxSessions must be positive" }
    }

    fun register(connection: ByteStreamConnection): Long? {
        val reservation = try {
            synchronized(lock) {
                if (closed || sessions.size >= maxSessions) {
                    null
                } else {
                    val id = nextId.getAndIncrement()
                    val session = sessionFactory(
                        connection,
                        { frame -> onFrame(id, frame) },
                        { cause -> handleClosed(id, cause) }
                    )
                    sessions[id] = session
                    id to session
                }
            }
        } catch (error: Throwable) {
            try { connection.close() } catch (_: Throwable) { }
            throw error
        } ?: run {
            try { connection.close() } catch (_: Throwable) { }
            return null
        }

        val (id, session) = reservation
        try {
            session.start()
            val stillRegistered = synchronized(lock) {
                !closed && sessions[id] === session
            }
            if (!stillRegistered) {
                session.close()
                return null
            }
            return id
        } catch (error: Throwable) {
            synchronized(lock) {
                if (sessions[id] === session) sessions.remove(id)
            }
            try { session.close() } catch (_: Throwable) { }
            throw error
        }
    }

    fun sendFrame(sessionId: Long, wireFrame: ByteArray): OutboundOfferResult {
        val session = synchronized(lock) { sessions[sessionId] }
            ?: return OutboundOfferResult.CLOSED
        return session.sendFrame(wireFrame)
    }

    fun closeSession(sessionId: Long): Boolean {
        val session = synchronized(lock) { sessions.remove(sessionId) } ?: return false
        session.close()
        return true
    }

    fun activeSessionCount(): Int = synchronized(lock) { sessions.size }

    private fun handleClosed(sessionId: Long, cause: Throwable?) {
        synchronized(lock) { sessions.remove(sessionId) }
        onSessionClosed(sessionId, cause)
    }

    override fun close() {
        val toClose = synchronized(lock) {
            if (closed) return
            closed = true
            sessions.values.toList().also { sessions.clear() }
        }
        toClose.forEach { session ->
            try { session.close() } catch (_: Throwable) { }
        }
    }

    companion object {
        fun configured(
            config: LegacySessionConfig,
            clientToServer: Boolean,
            onFrame: (Long, LegacyFrame) -> Unit,
            onSessionClosed: (Long, Throwable?) -> Unit = { _, _ -> }
        ): LegacyStreamSessionRegistry = LegacyStreamSessionRegistry(
            maxSessions = config.maxSessions,
            sessionFactory = { connection, frameHandler, closedHandler ->
                LegacyStreamSession(
                    connection = connection,
                    outboundQueueCapacity = config.outboundQueueCapacity,
                    clientToServer = clientToServer,
                    inboundRateLimiter = TokenBucketRateLimiter(
                        config.inboundRateCapacity,
                        config.inboundRateRefillPerSecond
                    ),
                    onFrame = frameHandler,
                    onClosed = closedHandler
                )
            },
            onFrame = onFrame,
            onSessionClosed = onSessionClosed
        )
    }
}
