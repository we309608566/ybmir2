package com.mir2.server

import java.util.concurrent.ConcurrentHashMap

class World(private val db: Db) {
    data class Session(var account: String? = null, var character: Db.Character? = null)
    private val sessions = ConcurrentHashMap<String, Session>()

    fun session(id: String) = sessions.computeIfAbsent(id) { Session() }
    fun login(session: Session, account: String, password: String): Boolean {
        if (!db.authenticate(account, password)) return false
        session.account = account
        return true
    }
    fun selectCharacter(session: Session): Db.Character? {
        val account = session.account ?: return null
        return db.character(account).also { session.character = it }
    }
    fun move(session: Session, x: Int, y: Int): Db.Character? {
        val character = session.character ?: return null
        val nx = x.coerceIn(0, 255)
        val ny = y.coerceIn(0, 255)
        db.updatePosition(character.name, nx, ny)
        return character.copy(x = nx, y = ny).also { session.character = it }
    }
}
