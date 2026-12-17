package com.mir2.core.protocol.legacy

/** Classic client flow states spanning the logical LoginSrv -> SelGate -> GameGate handoff. */
enum class LegacyLoginPhase {
    CONNECTED,
    AUTHENTICATED,
    CHARACTER_LIST_READY,
    PLAY_PENDING,
    IN_WORLD,
    CLOSED
}

enum class LegacyRequestKind {
    PROTOCOL,
    REGISTER_ACCOUNT,
    CHANGE_PASSWORD,
    AUTHENTICATE,
    SELECT_SERVER,
    UPDATE_ACCOUNT,
    QUERY_CHARACTERS,
    CREATE_CHARACTER,
    DELETE_CHARACTER,
    SELECT_CHARACTER,
    RUN_LOGIN
}

object LegacyClientOpcode {
    const val CM_QUERYCHR = 100
    const val CM_NEWCHR = 101
    const val CM_DELCHR = 102
    const val CM_SELCHR = 103
    const val CM_SELECTSERVER = 104
    const val CM_PROTOCOL = 2000
    const val CM_IDPASSWORD = 2001
    const val CM_ADDNEWUSER = 2002
    const val CM_CHANGEPASSWORD = 2003
    const val CM_UPDATEUSER = 2004
}

/**
 * Enforces only the flow ordering established by the reference sources.
 * Business handlers must call complete() only after their DB/auth operation succeeds.
 */
class LegacyLoginSessionStateMachine {
    @Volatile
    var phase: LegacyLoginPhase = LegacyLoginPhase.CONNECTED
        private set
    private var pending: LegacyRequestKind? = null

    @Synchronized
    fun begin(opcode: Int): LegacyRequestKind? {
        if (pending != null || phase == LegacyLoginPhase.CLOSED || phase == LegacyLoginPhase.IN_WORLD) return null
        val kind = when (phase) {
            LegacyLoginPhase.CONNECTED -> when (opcode) {
                LegacyClientOpcode.CM_PROTOCOL -> LegacyRequestKind.PROTOCOL
                LegacyClientOpcode.CM_ADDNEWUSER -> LegacyRequestKind.REGISTER_ACCOUNT
                LegacyClientOpcode.CM_CHANGEPASSWORD -> LegacyRequestKind.CHANGE_PASSWORD
                LegacyClientOpcode.CM_IDPASSWORD -> LegacyRequestKind.AUTHENTICATE
                else -> null
            }
            LegacyLoginPhase.AUTHENTICATED -> when (opcode) {
                LegacyClientOpcode.CM_SELECTSERVER -> LegacyRequestKind.SELECT_SERVER
                LegacyClientOpcode.CM_UPDATEUSER -> LegacyRequestKind.UPDATE_ACCOUNT
                LegacyClientOpcode.CM_QUERYCHR -> LegacyRequestKind.QUERY_CHARACTERS
                LegacyClientOpcode.CM_NEWCHR -> LegacyRequestKind.CREATE_CHARACTER
                LegacyClientOpcode.CM_DELCHR -> LegacyRequestKind.DELETE_CHARACTER
                else -> null
            }
            LegacyLoginPhase.CHARACTER_LIST_READY -> when (opcode) {
                LegacyClientOpcode.CM_SELECTSERVER -> LegacyRequestKind.SELECT_SERVER
                LegacyClientOpcode.CM_UPDATEUSER -> LegacyRequestKind.UPDATE_ACCOUNT
                LegacyClientOpcode.CM_QUERYCHR -> LegacyRequestKind.QUERY_CHARACTERS
                LegacyClientOpcode.CM_NEWCHR -> LegacyRequestKind.CREATE_CHARACTER
                LegacyClientOpcode.CM_DELCHR -> LegacyRequestKind.DELETE_CHARACTER
                LegacyClientOpcode.CM_SELCHR -> LegacyRequestKind.SELECT_CHARACTER
                else -> null
            }
            LegacyLoginPhase.PLAY_PENDING -> null
            LegacyLoginPhase.IN_WORLD, LegacyLoginPhase.CLOSED -> null
        }
        pending = kind
        return kind
    }

    @Synchronized
    fun beginRawRunLogin(): LegacyRequestKind? {
        if (pending != null || phase != LegacyLoginPhase.PLAY_PENDING) return null
        return LegacyRequestKind.RUN_LOGIN.also { pending = it }
    }

    @Synchronized
    fun complete(kind: LegacyRequestKind, success: Boolean) {
        check(phase != LegacyLoginPhase.CLOSED) { "login session is closed" }
        check(pending == kind) { "completed request does not match the in-flight request" }
        pending = null
        if (!success) return
        phase = when (kind) {
            LegacyRequestKind.AUTHENTICATE -> {
                check(phase == LegacyLoginPhase.CONNECTED)
                LegacyLoginPhase.AUTHENTICATED
            }
            LegacyRequestKind.QUERY_CHARACTERS -> {
                check(phase == LegacyLoginPhase.AUTHENTICATED ||
                    phase == LegacyLoginPhase.CHARACTER_LIST_READY)
                LegacyLoginPhase.CHARACTER_LIST_READY
            }
            LegacyRequestKind.CREATE_CHARACTER,
            LegacyRequestKind.DELETE_CHARACTER -> {
                check(phase == LegacyLoginPhase.AUTHENTICATED ||
                    phase == LegacyLoginPhase.CHARACTER_LIST_READY)
                LegacyLoginPhase.AUTHENTICATED
            }
            LegacyRequestKind.SELECT_CHARACTER -> {
                check(phase == LegacyLoginPhase.CHARACTER_LIST_READY)
                LegacyLoginPhase.PLAY_PENDING
            }
            LegacyRequestKind.RUN_LOGIN -> {
                check(phase == LegacyLoginPhase.PLAY_PENDING)
                LegacyLoginPhase.IN_WORLD
            }
            LegacyRequestKind.PROTOCOL,
            LegacyRequestKind.REGISTER_ACCOUNT,
            LegacyRequestKind.CHANGE_PASSWORD,
            LegacyRequestKind.SELECT_SERVER,
            LegacyRequestKind.UPDATE_ACCOUNT -> phase
        }
    }

    @Synchronized
    fun close() {
        pending = null
        phase = LegacyLoginPhase.CLOSED
    }
}
