package com.mir2.core.transport

import java.io.Closeable
import java.io.InputStream
import java.io.OutputStream

/**
 * Transport-neutral byte stream contract.
 *
 * This layer intentionally exposes streams rather than inventing message boundaries,
 * packet headers, opcodes, or compression rules. Protocol framing belongs in a
 * separately validated protocol codec.
 */
interface ByteStreamTransport {
    val isRunning: Boolean

    /** Opens a new independent connection or throws if the endpoint is unavailable. */
    fun connect(): ByteStreamConnection
}

/**
 * One full-duplex byte stream. Implementations must document their threading model.
 * Callers should use dedicated IO workers and must not block the Android UI/render thread.
 */
interface ByteStreamConnection : Closeable {
    val input: InputStream
    val output: OutputStream
    val isOpen: Boolean
}

/** Result of attempting to enqueue data for asynchronous stream writing. */
enum class OutboundOfferResult {
    ACCEPTED,
    FULL,
    CLOSED
}

/**
 * Immutable ownership wrapper for queued outbound bytes.
 * The constructor copies the input so callers cannot mutate queued data afterward.
 */
class OutboundBytes(bytes: ByteArray) {
    private val value = bytes.copyOf()

    val size: Int
        get() = value.size

    fun copyToByteArray(): ByteArray = value.copyOf()
}
