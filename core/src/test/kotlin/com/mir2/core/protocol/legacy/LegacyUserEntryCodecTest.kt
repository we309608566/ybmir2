package com.mir2.core.protocol.legacy

import java.io.ByteArrayOutputStream
import java.nio.charset.Charset
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class LegacyUserEntryCodecTest {
    @Test
    fun decodesTwoIndependentlyEncodedRegistrationRecords() {
        val entry = ByteArrayOutputStream().apply {
            write(field("account", 11))
            write(field("secret", 11))
            write(field("Player", 21))
            write(field("ID123", 15))
            write(field("123456", 15))
            write(field("first question", 21))
            write(field("answer", 13))
            write(field("a@example.com", 41))
        }.toByteArray()
        val additional = ByteArrayOutputStream().apply {
            write(field("second question", 21))
            write(field("answer2", 13))
            write(field("1990/01/01", 11))
            write(field("13800000000", 16))
            write(field("memo", 41))
            write(field("memo2", 41))
        }.toByteArray()

        assertEquals(LegacyUserEntryCodec.USER_ENTRY_SIZE, entry.size)
        assertEquals(LegacyUserEntryCodec.USER_ENTRY_ADD_SIZE, additional.size)
        val encoded = LegacySixBitCodec.encode(entry) + LegacySixBitCodec.encode(additional)
        val decoded = LegacyUserEntryCodec.decodeRegistrationBody(encoded)

        assertEquals("account", decoded.entry.account)
        assertEquals("secret", decoded.entry.password)
        assertEquals("Player", decoded.entry.userName)
        assertEquals("a@example.com", decoded.entry.email)
        assertEquals("second question", decoded.additional.quiz2)
        assertEquals("1990/01/01", decoded.additional.birthday)
        assertEquals("memo2", decoded.additional.memo2)
    }

    @Test
    fun decodesChineseFieldsUsingTheLegacyAnsiCodePage() {
        val charset = Charset.forName("GBK")
        val entry = ByteArrayOutputStream().apply {
            write(field("account", 11))
            write(field("secret", 11))
            write(field("传奇玩家", 21, charset))
            write(field("", 15))
            write(field("", 15))
            write(field("", 21))
            write(field("", 13))
            write(field("", 41))
        }.toByteArray()
        val additional = ByteArray(LegacyUserEntryCodec.USER_ENTRY_ADD_SIZE)
        val encoded = LegacySixBitCodec.encode(entry) + LegacySixBitCodec.encode(additional)
        val decoded = LegacyUserEntryCodec.decodeRegistrationBody(encoded, charset)
        assertEquals("传奇玩家", decoded.entry.userName)
    }

    @Test
    fun registrationBodyRemainsSegmentedInsideStandardPacket() {
        val entry = ByteArrayOutputStream().apply {
            write(field("account", 11))
            write(field("secret", 11))
            write(field("Player", 21))
            write(field("", 15))
            write(field("", 15))
            write(field("", 21))
            write(field("", 13))
            write(field("", 41))
        }.toByteArray()
        val additional = ByteArray(LegacyUserEntryCodec.USER_ENTRY_ADD_SIZE)
        val encodedBody = LegacySixBitCodec.encode(entry) + LegacySixBitCodec.encode(additional)
        val message = LegacyDefaultMessage(0, 2002, 0, 0, 0)
        val wire = LegacyPacketCodec.encodeClientRawBody(message, encodedBody, syncCode = 1)
        val frame = LegacyFrameDecoder(clientToServer = true).feed(wire).single()
        val packet = LegacyPacketCodec.decodeStandard(frame)!!

        assertEquals(message, packet.message)
        assertArrayEquals(encodedBody, packet.rawBody)
        val decoded = LegacyUserEntryCodec.decodeRegistrationBody(packet.rawBody)
        assertEquals("account", decoded.entry.account)
        assertEquals("Player", decoded.entry.userName)
    }

    @Test
    fun rejectsTruncatedAndInvalidShortStringRecords() {
        assertThrows(LegacyUserEntryDecodeException::class.java) {
            LegacyUserEntryCodec.decodeRegistrationBody(ByteArray(100))
        }

        val malformedEntry = ByteArray(LegacyUserEntryCodec.USER_ENTRY_SIZE)
        malformedEntry[0] = 11
        val additional = ByteArray(LegacyUserEntryCodec.USER_ENTRY_ADD_SIZE)
        val encoded = LegacySixBitCodec.encode(malformedEntry) +
            LegacySixBitCodec.encode(additional)
        assertThrows(LegacyUserEntryDecodeException::class.java) {
            LegacyUserEntryCodec.decodeRegistrationBody(encoded)
        }
    }

    @Test
    fun encoderRoundTripsBothFixedRecordsWithoutMergingSegments() {
        val data = LegacyRegistrationData(
            entry = LegacyUserEntry(
                account = "account",
                password = "secret",
                userName = "传奇玩家",
                ssNo = "ID123",
                phone = "123456",
                quiz = "question",
                answer = "answer",
                email = "a@example.com"
            ),
            additional = LegacyUserEntryAdd(
                quiz2 = "second",
                answer2 = "answer2",
                birthday = "1990/01/01",
                mobilePhone = "13800000000",
                memo = "memo",
                memo2 = "memo2"
            )
        )
        val encoded = LegacyUserEntryCodec.encodeRegistrationBody(data)
        assertEquals(LegacyUserEntryCodec.REGISTRATION_BODY_MIN_SIZE, encoded.size)
        assertEquals(data, LegacyUserEntryCodec.decodeRegistrationBody(encoded))
    }

    @Test
    fun encoderRejectsFieldsThatExceedTheFixedByteCapacity() {
        val data = LegacyRegistrationData(
            entry = LegacyUserEntry(
                account = "account",
                password = "secret",
                userName = "this-name-is-too-long",
                ssNo = "",
                phone = "",
                quiz = "",
                answer = "",
                email = ""
            ),
            additional = LegacyUserEntryAdd("", "", "", "", "", "")
        )
        assertThrows(LegacyUserEntryEncodeException::class.java) {
            LegacyUserEntryCodec.encodeRegistrationBody(data)
        }
    }

    private fun field(value: String, width: Int, charset: Charset = Charsets.UTF_8): ByteArray {
        val bytes = value.toByteArray(charset)
        require(bytes.size <= width - 1)
        return ByteArray(width).also {
            it[0] = bytes.size.toByte()
            bytes.copyInto(it, 1)
        }
    }
}
