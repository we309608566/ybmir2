package com.mir2.core.protocol.legacy

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class LegacyPacketCodecTest {
    @Test
    fun clientPacketRoundTripsMessageAndSeparatelyEncodedBody() {
        val message = LegacyDefaultMessage(123456, 2001, 0, 0, 0)
        val body = "account/password".toByteArray(Charsets.US_ASCII)
        val wire = LegacyPacketCodec.encodeClient(message, body, syncCode = 4)
        val frame = LegacyFrameDecoder(clientToServer = true).feed(wire).single()
        val packet = LegacyPacketCodec.decodeStandard(frame)

        assertNotNull(packet)
        assertEquals(message, packet!!.message)
        assertArrayEquals(body, packet.body)
        assertArrayEquals(LegacySixBitCodec.encode(body), packet.rawBody)
        assertEquals('4'.code.toByte(), packet.clientSyncCode)
    }

    @Test
    fun serverPacketRoundTripsWithoutClientSyncDigit() {
        val message = LegacyDefaultMessage(0, 520, 0, 0, 0)
        val body = "hero/1/0".toByteArray(Charsets.US_ASCII)
        val wire = LegacyPacketCodec.encodeServer(message, body)
        val frame = LegacyFrameDecoder(clientToServer = false).feed(wire).single()
        val packet = LegacyPacketCodec.decodeStandard(frame)

        assertNotNull(packet)
        assertEquals(message, packet!!.message)
        assertArrayEquals(body, packet.body)
        assertArrayEquals(LegacySixBitCodec.encode(body), packet.rawBody)
        assertEquals(null, packet.clientSyncCode)
    }

    @Test
    fun rawRunLoginPayloadCanBeDecodedWithoutAssumingDefaultMessage() {
        val raw = "**account/hero/123/1200/1".toByteArray(Charsets.US_ASCII)
        val framePayload = LegacySixBitCodec.encode(raw)
        val frame = LegacyFrame(framePayload, '2'.code.toByte())
        assertEquals(
            String(raw, Charsets.US_ASCII),
            String(LegacyPacketCodec.decodeRawPayload(frame), Charsets.US_ASCII)
        )
    }
}
