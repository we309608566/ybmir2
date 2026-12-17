package com.mir2.core.protocol.legacy

/**
 * Encodes/decodes standard TDefaultMessage packets inside the legacy #...! frame.
 * The 12-byte message and optional body are 6-bit encoded as separate segments,
 * then concatenated exactly as the referenced Delphi/VC clients do.
 */
object LegacyPacketCodec {
    fun encodeClient(
        message: LegacyDefaultMessage,
        body: ByteArray = ByteArray(0),
        syncCode: Int
    ): ByteArray {
        return encodeClientRawBody(message, LegacySixBitCodec.encode(body), syncCode)
    }

    /** Appends a body that is already encoded as one or more independent 6-bit segments. */
    fun encodeClientRawBody(
        message: LegacyDefaultMessage,
        encodedBody: ByteArray,
        syncCode: Int
    ): ByteArray {
        val payload = message.encode() + encodedBody
        return LegacyFrameDecoder.encodeClientFrame(payload, syncCode)
    }

    fun encodeServer(
        message: LegacyDefaultMessage,
        body: ByteArray = ByteArray(0)
    ): ByteArray {
        return encodeServerRawBody(message, LegacySixBitCodec.encode(body))
    }

    /** Server-side counterpart for independently encoded fixed records. */
    fun encodeServerRawBody(
        message: LegacyDefaultMessage,
        encodedBody: ByteArray
    ): ByteArray {
        val payload = message.encode() + encodedBody
        return LegacyFrameDecoder.encodeServerFrame(payload)
    }

    fun decodeStandard(frame: LegacyFrame): LegacyPacket? {
        if (frame.payload.size < LegacyDefaultMessage.ENCODED_SIZE) return null
        val message = LegacyDefaultMessage.decode(frame.payload) ?: return null
        val encodedBody = frame.payload.copyOfRange(
            LegacyDefaultMessage.ENCODED_SIZE,
            frame.payload.size
        )
        val body = if (encodedBody.isEmpty()) {
            ByteArray(0)
        } else {
            LegacySixBitCodec.decode(encodedBody)
        }
        if (encodedBody.isNotEmpty() && body.isEmpty()) return null
        return LegacyPacket(message, body, frame.clientSyncCode, encodedBody)
    }

    /** Decodes a raw legacy payload such as the special **runlogin message. */
    fun decodeRawPayload(frame: LegacyFrame): ByteArray =
        LegacySixBitCodec.decode(frame.payload)
}

data class LegacyPacket(
    val message: LegacyDefaultMessage,
    val body: ByteArray,
    val clientSyncCode: Byte?,
    /** Original encoded body bytes, preserving separately encoded fixed records. */
    val rawBody: ByteArray = ByteArray(0)
)
