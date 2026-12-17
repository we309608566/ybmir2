package com.mir2.core.protocol.legacy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class LegacyLoginBodyCodecTest {
    @Test
    fun parsesCredentialAndCharacterBodies() {
        assertEquals(
            LegacyCredentials("account", "password"),
            LegacyLoginBodyCodec.parseCredentials(bytes("account/password"))
        )
        assertEquals(
            LegacyQueryCharacterRequest("account", "cert-123"),
            LegacyLoginBodyCodec.parseQueryCharacter(bytes("account/cert-123"))
        )
        assertEquals(
            LegacySelectCharacterRequest("account", "Hero"),
            LegacyLoginBodyCodec.parseSelectCharacter(bytes("account/Hero"))
        )
        assertEquals("Hero", LegacyLoginBodyCodec.parseDeleteCharacter(bytes("Hero")))
    }

    @Test
    fun parsesTabDelimitedPasswordChange() {
        assertEquals(
            LegacyChangePasswordRequest("account", "old", "new"),
            LegacyLoginBodyCodec.parseChangePassword(bytes("account\told\tnew"))
        )
    }

    @Test
    fun rejectsMalformedSeparatorsAndEmptyFields() {
        assertThrows(IllegalArgumentException::class.java) {
            LegacyLoginBodyCodec.parseCredentials(bytes("account"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            LegacyLoginBodyCodec.parseCredentials(bytes("/password"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            LegacyLoginBodyCodec.parseChangePassword(bytes("account\told"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            LegacyLoginBodyCodec.parseDeleteCharacter(bytes("Hero/name"))
        }
    }

    @Test
    fun parsesSpecialRawRunLoginPayload() {
        assertEquals(
            LegacyRunLoginRequest("account", "Hero", "123", "1200", "1"),
            LegacyLoginBodyCodec.parseRunLogin(bytes("**account/Hero/123/1200/1"))
        )
        assertThrows(IllegalArgumentException::class.java) {
            LegacyLoginBodyCodec.parseRunLogin(bytes("account/Hero/123/1200/1"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            LegacyLoginBodyCodec.parseRunLogin(bytes("**account/Hero/123/1200/1/extra"))
        }
    }

    @Test
    fun rawLoginParserConsumesDecodedLegacyFramePayload() {
        val raw = "**account/Hero/123/1200/1".toByteArray(Charsets.US_ASCII)
        val frame = LegacyFrame(LegacySixBitCodec.encode(raw), '3'.code.toByte())
        val decoded = LegacyPacketCodec.decodeRawPayload(frame)
        assertEquals(
            LegacyRunLoginRequest("account", "Hero", "123", "1200", "1"),
            LegacyLoginBodyCodec.parseRunLogin(decoded)
        )
    }

    private fun bytes(value: String) = value.toByteArray(Charsets.US_ASCII)
}
