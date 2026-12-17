package com.mir2.core.protocol

import com.mir2.core.config.PacketSessionConfig
import com.mir2.core.security.TokenBucketRateLimiter
import com.mir2.core.transport.ByteStreamConnection
import com.mir2.core.transport.OutboundOfferResult
import java.util.concurrent.atomic.AtomicLong

/**
 * Owns the lifecycle of packet sessions accepted by a server transport.
 *
 * Protocol limits and rate-limit policy remain the responsibility of the supplied
 * session factory; this registry does not invent wire or traffic configuration.
 */
class PacketSessionRegistry(
    private val maxSessions: Int,
    private val sessionFactory: (
        ByteStreamConnection,
        onPacket: (PacketFrame) -> Unit,
        onClosed: (Throwable?) -> Unit
    ) -> PacketStreamSession,
    private val onPacket: (Long, PacketFrame) -> Unit,
    private val onSessionClosed: (Long, Throwable?) -> Unit = { _, _ -> }
) : AutoCloseable {
    private val lock = Any()
    private val nextId = AtomicLong(1L)
    private val sessions = LinkedHashMap<Long, PacketStreamSession>()
    private var closed = false

    init {
        require(maxSessions > 0) { "maxSessions must be positive" }
    }

    /** Registers and starts a session, or closes the connection if capacity is exhausted. */
    fun register(connection: ByteStreamConnection): Long? = synchronized(lock) {
        if (closed || sessions.size >= maxSessions) {
            connection.close()
            return null
        }

        val id = nextId.getAndIncrement()
        val session = try {
            sessionFactory(
                connection,
                { packet -> onPacket(id, packet) },
                { cause -> handleClosed(id, cause) }
            )
        } catch (error: Throwable) {
            try { connection.close() } catch (_: Throwable) { }
            throw error
        }

        sessions[id] = session
        try {
            session.start()
            id
        } catch (error: Throwable) {
            sessions.remove(id)
            try { session.close() } catch (_: Throwable) { }
            throw error
        }
    }

    fun send(sessionId: Long, packet: PacketFrame): OutboundOfferResult {
        val session = synchronized(lock) { sessions[sessionId] }
            ?: return OutboundOfferResult.CLOSED
        return session.send(packet)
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
        /** Builds one independently rate-limited packet session per authenticated connection. */
        fun configured(
            config: PacketSessionConfig,
            onPacket: (Long, PacketFrame) -> Unit,
            onSessionClosed: (Long, Throwable?) -> Unit = { _, _ -> }
        ): PacketSessionRegistry = PacketSessionRegistry(
            maxSessions = config.maxSessions,
            sessionFactory = { connection, packetHandler, closedHandler ->
                val codec = PacketFrameCodec(config.maxPacketLength)
                PacketStreamSession(
                    connection = connection,
                    codec = codec,
                    maxPacketLength = config.maxPacketLength,
                    outboundCapacity = config.outboundQueueCapacity,
                    inboundRateLimiter = TokenBucketRateLimiter(
                        config.inboundRateCapacity,
                        config.inboundRateRefillPerSecond
                    ),
                    onPacket = packetHandler,
                    onClosed = closedHandler
                )
            },
            onPacket = onPacket,
            onSessionClosed = onSessionClosed
        )
    }
}
