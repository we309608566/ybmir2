package com.mir2.server

import java.io.File
import java.sql.Connection
import java.sql.DriverManager

class Db(file: File = File("mir2-server.db")) : AutoCloseable {
    private val connection: Connection

    init {
        connection = DriverManager.getConnection("jdbc:sqlite:${file.absolutePath}")
        connection.createStatement().use { statement ->
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS accounts (name TEXT PRIMARY KEY, password TEXT NOT NULL)")
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS characters (name TEXT PRIMARY KEY, account TEXT NOT NULL, job TEXT NOT NULL, level INTEGER NOT NULL, map_id INTEGER NOT NULL, x INTEGER NOT NULL, y INTEGER NOT NULL)")
            statement.executeUpdate("INSERT OR IGNORE INTO accounts(name,password) VALUES('123456','123456')")
            statement.executeUpdate("INSERT OR IGNORE INTO characters(name,account,job,level,map_id,x,y) VALUES('测试勇者','123456','战士',1,0,100,100)")
        }
    }

    @Synchronized
    fun registerAccount(account: String, password: String): Boolean {
        if (account.isBlank() || password.isBlank() || account.length > 32 || password.length > 64) return false
        return try {
            connection.prepareStatement("INSERT INTO accounts(name,password) VALUES(?,?)").use { ps ->
                ps.setString(1, account)
                ps.setString(2, password)
                ps.executeUpdate() == 1
            }
        } catch (_: java.sql.SQLException) {
            false
        }
    }

    @Synchronized
    fun changePassword(account: String, oldPassword: String, newPassword: String): Boolean {
        if (newPassword.isBlank() || newPassword.length > 64) return false
        return connection.prepareStatement("UPDATE accounts SET password=? WHERE name=? AND password=?").use { ps ->
            ps.setString(1, newPassword)
            ps.setString(2, account)
            ps.setString(3, oldPassword)
            ps.executeUpdate() == 1
        }
    }

    @Synchronized
    fun authenticate(account: String, password: String): Boolean {
        connection.prepareStatement("SELECT 1 FROM accounts WHERE name=? AND password=?").use { ps ->
            ps.setString(1, account)
            ps.setString(2, password)
            ps.executeQuery().use { rs -> return rs.next() }
        }
    }

    @Synchronized
    fun createCharacter(account: String, name: String, job: String): Boolean {
        if (name.length !in 2..12 || name.any { it.isWhitespace() } || job !in setOf("战士", "法师", "道士")) return false
        connection.prepareStatement("SELECT COUNT(*) FROM characters WHERE account=?").use { ps ->
            ps.setString(1, account)
            ps.executeQuery().use { rs ->
                if (rs.next() && rs.getInt(1) >= 3) return false
            }
        }
        return try {
            connection.prepareStatement(
                "INSERT INTO characters(name,account,job,level,map_id,x,y) VALUES(?,?,?,1,0,100,100)"
            ).use { ps ->
                ps.setString(1, name)
                ps.setString(2, account)
                ps.setString(3, job)
                ps.executeUpdate() == 1
            }
        } catch (_: java.sql.SQLException) {
            false
        }
    }

    @Synchronized
    fun characters(account: String): List<Character> {
        val result = ArrayList<Character>()
        connection.prepareStatement("SELECT name,job,level,map_id,x,y FROM characters WHERE account=? ORDER BY rowid").use { ps ->
            ps.setString(1, account)
            ps.executeQuery().use { rs ->
                while (rs.next()) {
                    result += Character(rs.getString(1), rs.getString(2), rs.getInt(3), rs.getInt(4), rs.getInt(5), rs.getInt(6))
                }
            }
        }
        return result
    }

    @Synchronized
    fun character(account: String): Character? {
        connection.prepareStatement("SELECT name,job,level,map_id,x,y FROM characters WHERE account=? LIMIT 1").use { ps ->
            ps.setString(1, account)
            ps.executeQuery().use { rs ->
                if (!rs.next()) return null
                return Character(rs.getString(1), rs.getString(2), rs.getInt(3), rs.getInt(4), rs.getInt(5), rs.getInt(6))
            }
        }
    }

    @Synchronized
    fun character(account: String, name: String): Character? {
        connection.prepareStatement("SELECT name,job,level,map_id,x,y FROM characters WHERE account=? AND name=? LIMIT 1").use { ps ->
            ps.setString(1, account)
            ps.setString(2, name)
            ps.executeQuery().use { rs ->
                if (!rs.next()) return null
                return Character(rs.getString(1), rs.getString(2), rs.getInt(3), rs.getInt(4), rs.getInt(5), rs.getInt(6))
            }
        }
    }

    @Synchronized
    fun deleteCharacter(account: String, name: String): Boolean {
        connection.prepareStatement("DELETE FROM characters WHERE account=? AND name=?").use { ps ->
            ps.setString(1, account)
            ps.setString(2, name)
            return ps.executeUpdate() == 1
        }
    }

    @Synchronized
    fun updatePosition(name: String, x: Int, y: Int) {
        connection.prepareStatement("UPDATE characters SET x=?,y=? WHERE name=?").use { ps ->
            ps.setInt(1, x); ps.setInt(2, y); ps.setString(3, name); ps.executeUpdate()
        }
    }

    override fun close() = connection.close()

    data class Character(val name: String, val job: String, val level: Int, val mapId: Int, val x: Int, val y: Int)
}
