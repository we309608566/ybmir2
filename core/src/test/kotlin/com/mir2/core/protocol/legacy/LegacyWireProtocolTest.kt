package com.mir2.core.protocol.legacy

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LegacyWireProtocolTest {
    @Test
    fun sixBitCodecMatchesKnownDelphiVectors() {
        assertArrayEquals(byteArrayOf(0x3C, 0x3C, 0x3C, 0x3C), LegacySixBitCodec.encode(byteArrayOf(0, 0, 0)))
        assertArrayEquals(byteArrayOf(0x7B, 0x7B, 0x7B, 0x7B), LegacySixBitCodec.encode(byteArrayOf(-1, -1, -1)))
        assertArrayEquals("NBQhWBx".toByteArray(Charsets.US_ASCII), LegacySixBitCodec.encode("Hello".toByteArray()))
        assertArrayEquals("Hello".toByteArray(), LegacySixBitCodec.decode("NBQhWBx".toByteArray(Charsets.US_ASCII)))
    }

    @Test
    fun defaultMessageUsesTwelveByteLittleEndianBodyAndSixteenCharacterEncoding() {
        val message = LegacyDefaultMessage(
            recog = 0x12345678,
            ident = 2001,
            param = 2,
            tag = 3,
            series = 4
        )
        val encoded = message.encode()
        assertEquals(LegacyDefaultMessage.ENCODED_SIZE, encoded.size)
        assertEquals(message, LegacyDefaultMessage.decode(encoded))
        assertNull(LegacyDefaultMessage.decode(encoded.copyOf(15)))
    }

    @Test
    fun frameDecoderHandlesFragmentationMultipleFramesCodesAndKeepalive() {
        var keepaliveCount = 0
        val codes = ArrayList<Byte>()
        val decoder = LegacyFrameDecoder(
            clientToServer = true,
            onKeepAlive = { keepaliveCount++ },
            onClientCode = { codes += it }
        )

        assertTrue(decoder.feed("#1hel".toByteArray()).isEmpty())
        val frames = decoder.feed("lo!*#2world!".toByteArray())
        assertEquals(2, frames.size)
        assertEquals("hello", String(frames[0].payload))
        assertEquals("world", String(frames[1].payload))
        assertEquals('1'.code.toByte(), frames[0].clientSyncCode)
        assertEquals('2'.code.toByte(), frames[1].clientSyncCode)
        assertEquals(listOf('1'.code.toByte(), '2'.code.toByte()), codes)
        assertEquals(1, keepaliveCount)
        assertEquals(0, decoder.pendingBytes())
    }

    @Test
    fun serverFramesDoNotStripLeadingDigits() {
        val decoder = LegacyFrameDecoder(clientToServer = false)
        val frame = decoder.feed("#123payload!".toByteArray()).single()
        assertEquals("123payload", String(frame.payload))
        assertNull(frame.clientSyncCode)
    }

    @Test
    fun oversizedPendingFrameIsRejectedAndDecoderCanBeReset() {
        val decoder = LegacyFrameDecoder(clientToServer = true)
        decoder.feed("#".toByteArray())
        try {
            decoder.feed(ByteArray(LegacyFrameDecoder.MAX_RECV_BUFFER) { 'x'.code.toByte() })
            throw AssertionError("expected overflow")
        } catch (expected: LegacyFrameOverflowException) {
            assertEquals(0, decoder.pendingBytes())
        }
    }

    @Test
    fun clientFrameEncoderValidatesSyncCode() {
        val encoded = LegacyFrameDecoder.encodeClientFrame("body".toByteArray(), 9)
        assertEquals("#9body!", String(encoded))
        assertNotNull(LegacyFrameDecoder.encodeServerFrame("body".toByteArray()))
    }
}
