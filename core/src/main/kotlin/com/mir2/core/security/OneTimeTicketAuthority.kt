package com.mir2.core.security

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/**
 * Issues short-lived, single-use tickets for the local transport handshake.
 *
 * The authority stores only SHA-256 digests, never the bearer ticket itself.
 * Ticket comparison uses MessageDigest.isEqual to avoid content-dependent
 * comparison timing. Expiry uses a monotonic millisecond clock, not wall time.
 */
class OneTimeTicketAuthority(
    private val ttlMillis: Long = DEFAULT_TTL_MILLIS,
    private val maxOutstanding: Int = DEFAULT_MAX_OUTSTANDING,
    private val nowMillis: () -> Long = { System.nanoTime() / NANOS_PER_MILLI },
    private val random: SecureRandom = SecureRandom()
) {
    private data class Entry(val digest: ByteArray, val expiresAt: Long)

    private val entries = ArrayList<Entry>()

    init {
        require(ttlMillis > 0) { "ttlMillis must be positive" }
        require(maxOutstanding > 0) { "maxOutstanding must be positive" }
    }

    /** Returns a URL-safe, unpadded 256-bit bearer ticket. */
    @Synchronized
    fun issue(): String {
        val now = nowMillis()
        purgeExpired(now)
        check(entries.size < maxOutstanding) { "too many outstanding tickets" }

        val bytes = ByteArray(TICKET_BYTES)
        random.nextBytes(bytes)
        val token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        val expiresAt = saturatingAdd(now, ttlMillis)
        entries.add(Entry(sha256(token.toByteArray(Charsets.US_ASCII)), expiresAt))
        bytes.fill(0)
        return token
    }

    /**
     * Consumes a ticket once. Invalid, expired, malformed, and replayed tickets
     * all return false. A matched ticket is removed before returning true.
     */
    @Synchronized
    fun consume(token: String): Boolean {
        val now = nowMillis()
        purgeExpired(now)
        if (token.isEmpty()) return false

        val candidate = sha256(token.toByteArray(Charsets.US_ASCII))
        var matchedIndex = -1
        entries.forEachIndexed { index, entry ->
            if (MessageDigest.isEqual(candidate, entry.digest)) matchedIndex = index
        }
        candidate.fill(0)
        if (matchedIndex < 0) return false
        entries.removeAt(matchedIndex).digest.fill(0)
        return true
    }

    @Synchronized
    fun outstandingCount(): Int {
        purgeExpired(nowMillis())
        return entries.size
    }

    @Synchronized
    fun clear() {
        entries.forEach { it.digest.fill(0) }
        entries.clear()
    }

    private fun purgeExpired(now: Long) {
        val iterator = entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (now >= entry.expiresAt) {
                entry.digest.fill(0)
                iterator.remove()
            }
        }
    }

    private fun saturatingAdd(a: Long, b: Long): Long =
        if (Long.MAX_VALUE - a < b) Long.MAX_VALUE else a + b

    private fun sha256(value: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(value)

    companion object {
        const val DEFAULT_TTL_MILLIS = 30_000L
        const val DEFAULT_MAX_OUTSTANDING = 64
        private const val TICKET_BYTES = 32
        private const val NANOS_PER_MILLI = 1_000_000L
    }
}
