package com.mir2.core.security

import org.junit.Assert.*
import org.junit.Test

class OneTimeTicketAuthorityTest {
    @Test fun ticketIsSingleUse() {
        val authority = OneTimeTicketAuthority()
        val ticket = authority.issue()
        assertTrue(authority.consume(ticket))
        assertFalse(authority.consume(ticket))
        assertEquals(0, authority.outstandingCount())
    }

    @Test fun invalidTicketDoesNotConsumeValidTicket() {
        val authority = OneTimeTicketAuthority()
        val ticket = authority.issue()
        assertFalse(authority.consume("not-a-ticket"))
        assertTrue(authority.consume(ticket))
    }

    @Test fun ticketExpires() {
        var now = 100L
        val authority = OneTimeTicketAuthority(ttlMillis = 50L, nowMillis = { now })
        val ticket = authority.issue()
        now = 150L
        assertFalse(authority.consume(ticket))
        assertEquals(0, authority.outstandingCount())
    }

    @Test fun outstandingTicketsAreBounded() {
        val authority = OneTimeTicketAuthority(maxOutstanding = 1)
        authority.issue()
        try {
            authority.issue()
            fail("expected capacity rejection")
        } catch (_: IllegalStateException) {
            // Expected: callers must not silently over-issue bearer tickets.
        }
    }

    @Test fun clearInvalidatesAllTickets() {
        val authority = OneTimeTicketAuthority()
        val ticket = authority.issue()
        authority.clear()
        assertFalse(authority.consume(ticket))
        assertEquals(0, authority.outstandingCount())
    }
}
