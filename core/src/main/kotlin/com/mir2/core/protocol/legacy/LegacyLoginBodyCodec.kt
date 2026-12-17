package com.mir2.core.protocol.legacy

import java.nio.charset.Charset

data class LegacyCredentials(val account: String, val password: String)
data class LegacyQueryCharacterRequest(val account: String, val certification: String)
data class LegacySelectCharacterRequest(val account: String, val characterName: String)
data class LegacyChangePasswordRequest(
    val account: String,
    val oldPassword: String,
    val newPassword: String
)
data class LegacyRunLoginRequest(
    val account: String,
    val characterName: String,
    val certification: String,
    val version: String,
    val runFlag: String
)

/** Parsers for body layouts cross-checked in the reference VC client and Go server. */
object LegacyLoginBodyCodec {
    private val DEFAULT_CHARSET = Charset.forName("GBK")

    fun parseCredentials(body: ByteArray, charset: Charset = DEFAULT_CHARSET): LegacyCredentials {
        val (first, second) = splitOnce(decode(body, charset), '/', "account/password")
        return LegacyCredentials(first, second)
    }

    fun parseQueryCharacter(
        body: ByteArray,
        charset: Charset = DEFAULT_CHARSET
    ): LegacyQueryCharacterRequest {
        val (account, certification) = splitOnce(
            decode(body, charset),
            '/',
            "account/certification"
        )
        return LegacyQueryCharacterRequest(account, certification)
    }

    fun parseSelectCharacter(
        body: ByteArray,
        charset: Charset = DEFAULT_CHARSET
    ): LegacySelectCharacterRequest {
        val (account, characterName) = splitOnce(
            decode(body, charset),
            '/',
            "account/characterName"
        )
        return LegacySelectCharacterRequest(account, characterName)
    }

    fun parseDeleteCharacter(body: ByteArray, charset: Charset = DEFAULT_CHARSET): String {
        val name = decode(body, charset)
        require(name.isNotBlank()) { "character name must not be blank" }
        require('/' !in name && '\t' !in name) { "character name contains a protocol separator" }
        return name
    }

    fun parseRunLogin(
        payload: ByteArray,
        charset: Charset = DEFAULT_CHARSET
    ): LegacyRunLoginRequest {
        val raw = decode(payload, charset)
        require(raw.startsWith("**")) { "raw login payload must start with **" }
        require(raw.count { it == '/' } == 4) {
            "raw login payload must contain exactly five slash-separated fields"
        }
        val parts = raw.substring(2).split('/', limit = 5)
        require(parts.size == 5 && parts.all { it.isNotEmpty() }) {
            "raw login payload must be **account/characterName/certification/version/flag"
        }
        return LegacyRunLoginRequest(parts[0], parts[1], parts[2], parts[3], parts[4])
    }

    fun parseChangePassword(
        body: ByteArray,
        charset: Charset = DEFAULT_CHARSET
    ): LegacyChangePasswordRequest {
        val parts = decode(body, charset).split('\t')
        require(parts.size == 3 && parts.all { it.isNotEmpty() }) {
            "change-password body must be account<TAB>oldPassword<TAB>newPassword"
        }
        return LegacyChangePasswordRequest(parts[0], parts[1], parts[2])
    }

    private fun decode(body: ByteArray, charset: Charset): String {
        require(body.isNotEmpty()) { "legacy message body must not be empty" }
        return String(body, charset)
    }

    private fun splitOnce(value: String, separator: Char, layout: String): Pair<String, String> {
        val index = value.indexOf(separator)
        require(index > 0 && index < value.lastIndex) {
            "legacy body must match $layout"
        }
        return value.substring(0, index) to value.substring(index + 1)
    }
}
