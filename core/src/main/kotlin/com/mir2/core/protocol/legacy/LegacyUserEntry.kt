package com.mir2.core.protocol.legacy

import java.nio.charset.Charset

data class LegacyUserEntry(
    val account: String,
    val password: String,
    val userName: String,
    val ssNo: String,
    val phone: String,
    val quiz: String,
    val answer: String,
    val email: String
)

data class LegacyUserEntryAdd(
    val quiz2: String,
    val answer2: String,
    val birthday: String,
    val mobilePhone: String,
    val memo: String,
    val memo2: String
)

data class LegacyRegistrationData(
    val entry: LegacyUserEntry,
    val additional: LegacyUserEntryAdd
)

class LegacyUserEntryDecodeException(message: String) : IllegalArgumentException(message)

/**
 * Delphi TUserEntry (148 bytes) and TUserEntryAdd (143 bytes) codec.
 * The two fixed records are separate 6-bit encoded segments on the wire.
 */
object LegacyUserEntryCodec {
    const val USER_ENTRY_SIZE = 148
    const val USER_ENTRY_ADD_SIZE = 143
    const val USER_ENTRY_ENCODED_SIZE = 198
    const val USER_ENTRY_ADD_ENCODED_SIZE = 191
    const val REGISTRATION_BODY_MIN_SIZE = USER_ENTRY_ENCODED_SIZE + USER_ENTRY_ADD_ENCODED_SIZE

    private val DEFAULT_CHARSET = Charset.forName("GBK")

    fun decodeRegistrationBody(
        encodedBody: ByteArray,
        charset: Charset = DEFAULT_CHARSET
    ): LegacyRegistrationData {
        if (encodedBody.size < REGISTRATION_BODY_MIN_SIZE) {
            throw LegacyUserEntryDecodeException(
                "registration body requires at least $REGISTRATION_BODY_MIN_SIZE encoded bytes"
            )
        }
        val entryBytes = decodeSegment(
            encodedBody.copyOfRange(0, USER_ENTRY_ENCODED_SIZE),
            USER_ENTRY_SIZE,
            "TUserEntry"
        )
        val additionalBytes = decodeSegment(
            encodedBody.copyOfRange(USER_ENTRY_ENCODED_SIZE, REGISTRATION_BODY_MIN_SIZE),
            USER_ENTRY_ADD_SIZE,
            "TUserEntryAdd"
        )

        val entry = FieldReader(entryBytes, charset)
        val decodedEntry = LegacyUserEntry(
            account = entry.read(11),
            password = entry.read(11),
            userName = entry.read(21),
            ssNo = entry.read(15),
            phone = entry.read(15),
            quiz = entry.read(21),
            answer = entry.read(13),
            email = entry.read(41)
        )
        val additional = FieldReader(additionalBytes, charset)
        val decodedAdditional = LegacyUserEntryAdd(
            quiz2 = additional.read(21),
            answer2 = additional.read(13),
            birthday = additional.read(11),
            mobilePhone = additional.read(16),
            memo = additional.read(41),
            memo2 = additional.read(41)
        )
        entry.requireFullyConsumed(USER_ENTRY_SIZE)
        additional.requireFullyConsumed(USER_ENTRY_ADD_SIZE)
        return LegacyRegistrationData(decodedEntry, decodedAdditional)
    }

    private fun decodeSegment(encoded: ByteArray, expectedSize: Int, name: String): ByteArray {
        val decoded = LegacySixBitCodec.decode(encoded)
        if (decoded.size != expectedSize) {
            throw LegacyUserEntryDecodeException(
                "$name decoded ${decoded.size} bytes; expected $expectedSize"
            )
        }
        return decoded
    }

    private class FieldReader(
        private val bytes: ByteArray,
        private val charset: Charset
    ) {
        private var offset = 0

        fun read(width: Int): String {
            if (width <= 1 || offset + width > bytes.size) {
                throw LegacyUserEntryDecodeException("invalid short-string field width $width")
            }
            val length = bytes[offset].toInt() and 0xff
            if (length > width - 1) {
                throw LegacyUserEntryDecodeException(
                    "short-string length $length exceeds field capacity ${width - 1}"
                )
            }
            val value = String(bytes, offset + 1, length, charset)
            offset += width
            return value
        }

        fun requireFullyConsumed(expected: Int) {
            if (offset != expected || bytes.size != expected) {
                throw LegacyUserEntryDecodeException(
                    "record consumed $offset bytes; expected $expected"
                )
            }
        }
    }
}
