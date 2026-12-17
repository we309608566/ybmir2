package com.mir2.core.protocol.legacy

import com.mir2.core.security.TokenBucketRateLimiter
import com.mir2.core.transport.ByteStreamConnection
import com.mir2.core.transport.ByteStreamSession
import com.mir2.core.transport.OutboundOfferResult

/**
 * Legacy Mir2 frame session over the shared byte-stream transport.
 * It preserves #...! boundaries across arbitrary socket reads and charges
 * the inbound limiter once per complete frame, not once per read chunk.
 */
class LegacyStreamSession(
    connection: ByteStreamConnection,
    outboundQueueCapacity: Int,
    clientToServer: Boolean,
    private val inboundRateLimiter: TokenBucketRateLimiter,
    private val onFrame: (LegacyFrame) -> Unit,
    onKeepAlive: () -> Unit = {},
    onClientCode: (Byte) -> Unit = {},
    onClosed: (Throwable?) -> Unit = {}
) : AutoCloseable {
    private val decoder = LegacyFrameDecoder(
        clientToServer = clientToServer,
        onKeepAlive = onKeepAlive,
        onClientCode = onClientCode
    )
    private val stream = ByteStreamSession(
        connection = connection,
        outboundCapacity = outboundQueueCapacity,
        onBytesReceived = ::handleBytes,
        onClosed = onClosed
    )

    fun start() = stream.start()

    /** Queues a complete legacy wire frame (including #...! or keepalive '*'). */
    fun sendFrame(wireBytes: ByteArray): OutboundOfferResult = stream.send(wireBytes)

    val isRunning: Boolean
        get() = stream.isRunning

    fun pendingFrameBytes(): Int = decoder.pendingBytes()

    private fun handleBytes(bytes: ByteArray) {
        val frames = decoder.feed(bytes)
        for (frame in frames) {
            if (!inboundRateLimiter.tryAcquire()) {
                throw LegacyInboundRateLimitExceededException()
            }
            onFrame(frame)
        }
    }

    override fun close() {
        decoder.reset()
        stream.close()
    }
}

class LegacyInboundRateLimitExceededException :
    IllegalStateException("legacy inbound frame rate limit exceeded")
