package com.mir2.core.protocol.legacy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Test

class LegacyLoginSessionStateMachineTest {
    @Test
    fun enforcesLoginQuerySelectAndRunLoginOrder() {
        val state = LegacyLoginSessionStateMachine()
        assertEquals(LegacyRequestKind.AUTHENTICATE, state.begin(LegacyClientOpcode.CM_IDPASSWORD))
        state.complete(LegacyRequestKind.AUTHENTICATE, success = true)
        assertEquals(LegacyLoginPhase.AUTHENTICATED, state.phase)

        assertEquals(LegacyRequestKind.QUERY_CHARACTERS, state.begin(LegacyClientOpcode.CM_QUERYCHR))
        state.complete(LegacyRequestKind.QUERY_CHARACTERS, success = true)
        assertEquals(LegacyLoginPhase.CHARACTER_LIST_READY, state.phase)

        assertEquals(LegacyRequestKind.SELECT_CHARACTER, state.begin(LegacyClientOpcode.CM_SELCHR))
        state.complete(LegacyRequestKind.SELECT_CHARACTER, success = true)
        assertEquals(LegacyLoginPhase.PLAY_PENDING, state.phase)
        assertNull(state.begin(LegacyClientOpcode.CM_QUERYCHR))
        assertEquals(LegacyRequestKind.RUN_LOGIN, state.beginRawRunLogin())
        state.complete(LegacyRequestKind.RUN_LOGIN, success = true)
        assertEquals(LegacyLoginPhase.IN_WORLD, state.phase)
    }

    @Test
    fun createOrDeleteInvalidatesPreviouslyQueriedCharacterList() {
        val state = authenticatedState()
        assertEquals(LegacyRequestKind.QUERY_CHARACTERS, state.begin(LegacyClientOpcode.CM_QUERYCHR))
        state.complete(LegacyRequestKind.QUERY_CHARACTERS, success = true)
        assertEquals(LegacyLoginPhase.CHARACTER_LIST_READY, state.phase)

        assertEquals(LegacyRequestKind.CREATE_CHARACTER, state.begin(LegacyClientOpcode.CM_NEWCHR))
        state.complete(LegacyRequestKind.CREATE_CHARACTER, success = true)
        assertEquals(LegacyLoginPhase.AUTHENTICATED, state.phase)
        assertNull(state.begin(LegacyClientOpcode.CM_SELCHR))
    }

    @Test
    fun failedOperationDoesNotAdvanceState() {
        val state = LegacyLoginSessionStateMachine()
        assertEquals(LegacyRequestKind.AUTHENTICATE, state.begin(LegacyClientOpcode.CM_IDPASSWORD))
        state.complete(LegacyRequestKind.AUTHENTICATE, success = false)
        assertEquals(LegacyLoginPhase.CONNECTED, state.phase)
        assertNotNull(state.begin(LegacyClientOpcode.CM_IDPASSWORD))
    }

    @Test
    fun closedSessionRejectsFurtherRequests() {
        val state = LegacyLoginSessionStateMachine()
        state.close()
        assertEquals(LegacyLoginPhase.CLOSED, state.phase)
        assertNull(state.begin(LegacyClientOpcode.CM_IDPASSWORD))
        assertNull(state.beginRawRunLogin())
    }

    @Test
    fun permitsOnlyOneInFlightRequestAndRequiresMatchingCompletion() {
        val state = LegacyLoginSessionStateMachine()
        assertEquals(LegacyRequestKind.AUTHENTICATE, state.begin(LegacyClientOpcode.CM_IDPASSWORD))
        assertNull(state.begin(LegacyClientOpcode.CM_IDPASSWORD))
        org.junit.Assert.assertThrows(IllegalStateException::class.java) {
            state.complete(LegacyRequestKind.REGISTER_ACCOUNT, success = true)
        }
        state.complete(LegacyRequestKind.AUTHENTICATE, success = false)
        assertNotNull(state.begin(LegacyClientOpcode.CM_IDPASSWORD))
    }

    private fun authenticatedState() = LegacyLoginSessionStateMachine().apply {
        begin(LegacyClientOpcode.CM_IDPASSWORD)
        complete(LegacyRequestKind.AUTHENTICATE, success = true)
    }
}
