package com.mir2.core.protocol

import com.mir2.core.security.TokenBucketRateLimiter
import com.mir2.core.transport.ByteStreamConnection
import com.mir2.core.transport.ByteStreamSession
import com.mir2.core.transport.OutboundOfferResult

/**
 * Packet-aware session layered over either LocalSocket or TCP byte streams.
 * One token is charged per decoded inbound packet, not per socket read chunk.
 */
class PacketStreamSession(
    connection: ByteStreamConnection,
    private val codec: PacketFrameCodec,
    maxPacketLength: Int,
    outboundCapacity: Int,
    private val inboundRateLimiter: TokenBucketRateLimiter,
    private val onPacket: (PacketFrame) -> Unit,
    onClosed: (Throwable?) -> Unit = {}
) : AutoCloseable {
    private val decoder = PacketStreamDecoder(codec, maxPacketLength)
    private val stream = ByteStreamSession(
        connection = connection,
        outboundCapacity = outboundCapacity,
        onBytesReceived = ::handleBytes,
        onClosed = onClosed
    )

    fun start() = stream.start()

    fun send(packet: PacketFrame): OutboundOfferResult =
        stream.send(codec.encode(packet))

    val isRunning: Boolean
        get() = stream.isRunning

    private fun handleBytes(bytes: ByteArray) {
        val packets = decoder.append(bytes)
        for (packet in packets) {
            if (!inboundRateLimiter.tryAcquire()) {
                throw InboundRateLimitExceededException()
            }
            onPacket(packet)
        }
    }

    override fun close() {
        decoder.reset()
        stream.close()
    }
}

class InboundRateLimitExceededException :
    IllegalStateException("inbound packet rate limit exceeded")
