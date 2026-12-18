package com.mir2.server

import java.io.File
import java.sql.Connection
import java.sql.DriverManager
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

class Db(file: File = File("mir2-server.db")) : AutoCloseable {
    private val connection: Connection

    init {
        connection = DriverManager.getConnection("jdbc:sqlite:${file.absolutePath}")
        connection.createStatement().use { statement ->
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS accounts (name TEXT PRIMARY KEY, password TEXT NOT NULL)")
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS characters (name TEXT PRIMARY KEY, account TEXT NOT NULL, job TEXT NOT NULL, level INTEGER NOT NULL, map_id INTEGER NOT NULL, x INTEGER NOT NULL, y INTEGER NOT NULL, gender TEXT NOT NULL DEFAULT '男')")
            val columns = statement.executeQuery("PRAGMA table_info(characters)").use { rs ->
                buildSet { while (rs.next()) add(rs.getString("name")) }
            }
            if ("gender" !in columns) {
                statement.executeUpdate("ALTER TABLE characters ADD COLUMN gender TEXT NOT NULL DEFAULT '男'")
            }
            statement.executeUpdate("INSERT OR IGNORE INTO accounts(name,password) VALUES('123456','123456')")
            statement.executeUpdate("INSERT OR IGNORE INTO characters(name,account,job,level,map_id,x,y) VALUES('测试勇者','123456','战士',1,0,100,100)")
        }
    }

    @Synchronized
    fun registerAccount(account: String, password: String): Boolean {
        if (account.isBlank() || password.length !in 6..64 || account.length > 32) return false
        return try {
            connection.prepareStatement("INSERT INTO accounts(name,password) VALUES(?,?)").use { ps ->
                ps.setString(1, account)
                ps.setString(2, hashPassword(password))
                ps.executeUpdate() == 1
            }
        } catch (_: java.sql.SQLException) {
            false
        }
    }

    @Synchronized
    fun changePassword(account: String, oldPassword: String, newPassword: String): Boolean {
        if (newPassword.length !in 6..64) return false
        val stored = connection.prepareStatement("SELECT password FROM accounts WHERE name=?").use { ps ->
            ps.setString(1, account)
            ps.executeQuery().use { rs -> if (rs.next()) rs.getString(1) else null }
        } ?: return false
        if (!verifyPassword(oldPassword, stored)) return false
        return connection.prepareStatement("UPDATE accounts SET password=? WHERE name=?").use { ps ->
            ps.setString(1, hashPassword(newPassword))
            ps.setString(2, account)
            ps.executeUpdate() == 1
        }
    }

    @Synchronized
    fun authenticate(account: String, password: String): Boolean {
        val stored = connection.prepareStatement("SELECT password FROM accounts WHERE name=?").use { ps ->
            ps.setString(1, account)
            ps.executeQuery().use { rs -> if (rs.next()) rs.getString(1) else null }
        } ?: return false
        if (!verifyPassword(password, stored)) return false
        // Upgrade the seeded/legacy plaintext account record after its first successful login.
        if (!stored.startsWith("pbkdf2\$")) {
            connection.prepareStatement("UPDATE accounts SET password=? WHERE name=?").use { ps ->
                ps.setString(1, hashPassword(password))
                ps.setString(2, account)
                ps.executeUpdate()
            }
        }
        return true
    }

    private fun hashPassword(password: String): String {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val spec = PBEKeySpec(password.toCharArray(), salt, PBKDF2_ITERATIONS, HASH_BITS)
        val hash = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        spec.clearPassword()
        return "pbkdf2\$" + PBKDF2_ITERATIONS + "\$" +
            Base64.getEncoder().withoutPadding().encodeToString(salt) + "\$" +
            Base64.getEncoder().withoutPadding().encodeToString(hash)
    }

    private fun verifyPassword(password: String, stored: String): Boolean {
        if (!stored.startsWith("pbkdf2\$")) return stored == password
        return try {
            val parts = stored.split('$')
            if (parts.size != 4 || parts[1].toInt() !in 10_000..1_000_000) return false
            val iterations = parts[1].toInt()
            val salt = Base64.getDecoder().decode(parts[2])
            val expected = Base64.getDecoder().decode(parts[3])
            val spec = PBEKeySpec(password.toCharArray(), salt, iterations, expected.size * 8)
            val actual = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            spec.clearPassword()
            java.security.MessageDigest.isEqual(expected, actual)
        } catch (_: Throwable) {
            false
        }
    }

    private companion object {
        const val PBKDF2_ITERATIONS = 120_000
        const val HASH_BITS = 256
    }

    @Synchronized
    fun createCharacter(account: String, name: String, job: String, gender: String = "男"): Boolean {
        if (name.length !in 2..12 || name.any { it.isWhitespace() } || job !in setOf("战士", "法师", "道士") || gender !in setOf("男", "女")) return false
        connection.prepareStatement("SELECT COUNT(*) FROM characters WHERE account=?").use { ps ->
            ps.setString(1, account)
            ps.executeQuery().use { rs ->
                if (rs.next() && rs.getInt(1) >= 3) return false
            }
        }
        return try {
            connection.prepareStatement(
                "INSERT INTO characters(name,account,job,level,map_id,x,y,gender) VALUES(?,?,?,1,0,100,100,?)"
            ).use { ps ->
                ps.setString(1, name)
                ps.setString(2, account)
                ps.setString(3, job)
                ps.setString(4, gender)
                ps.executeUpdate() == 1
            }
        } catch (_: java.sql.SQLException) {
            false
        }
    }

    @Synchronized
    fun characters(account: String): List<Character> {
        val result = ArrayList<Character>()
        connection.prepareStatement("SELECT name,job,level,map_id,x,y,gender FROM characters WHERE account=? ORDER BY rowid").use { ps ->
            ps.setString(1, account)
            ps.executeQuery().use { rs ->
                while (rs.next()) {
                    result += Character(rs.getString(1), rs.getString(2), rs.getInt(3), rs.getInt(4), rs.getInt(5), rs.getInt(6), rs.getString(7))
                }
            }
        }
        return result
    }

    @Synchronized
    fun character(account: String): Character? {
        connection.prepareStatement("SELECT name,job,level,map_id,x,y,gender FROM characters WHERE account=? LIMIT 1").use { ps ->
            ps.setString(1, account)
            ps.executeQuery().use { rs ->
                if (!rs.next()) return null
                return Character(rs.getString(1), rs.getString(2), rs.getInt(3), rs.getInt(4), rs.getInt(5), rs.getInt(6), rs.getString(7))
            }
        }
    }

    @Synchronized
    fun character(account: String, name: String): Character? {
        connection.prepareStatement("SELECT name,job,level,map_id,x,y,gender FROM characters WHERE account=? AND name=? LIMIT 1").use { ps ->
            ps.setString(1, account)
            ps.setString(2, name)
            ps.executeQuery().use { rs ->
                if (!rs.next()) return null
                return Character(rs.getString(1), rs.getString(2), rs.getInt(3), rs.getInt(4), rs.getInt(5), rs.getInt(6), rs.getString(7))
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

    data class Character(val name: String, val job: String, val level: Int, val mapId: Int, val x: Int, val y: Int, val gender: String = "男")
}
