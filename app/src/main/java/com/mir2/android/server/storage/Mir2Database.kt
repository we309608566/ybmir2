package com.mir2.android.server.storage

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import android.database.sqlite.SQLiteOpenHelper
import com.mir2.core.storage.DatabaseExecutorClosedException
import com.mir2.core.storage.SerialDatabaseExecutor
import com.mir2.core.protocol.legacy.LegacyRegistrationData
import java.util.concurrent.Callable
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.Locale

/**
 * Private app-database schema based on the documented account/character model
 * used by the MIR2 reference server. This is not claimed to be a byte-compatible
 * replacement for an existing official DB file.
 */
class Mir2DatabaseHelper(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DATABASE_NAME, null, DATABASE_VERSION) {

    init {
        setWriteAheadLoggingEnabled(true)
    }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE accounts (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                username TEXT UNIQUE NOT NULL,
                password_hash TEXT NOT NULL,
                user_name TEXT NOT NULL DEFAULT '',
                ss_no TEXT NOT NULL DEFAULT '',
                phone TEXT NOT NULL DEFAULT '',
                quiz TEXT NOT NULL DEFAULT '',
                answer TEXT NOT NULL DEFAULT '',
                email TEXT NOT NULL DEFAULT '',
                quiz2 TEXT NOT NULL DEFAULT '',
                answer2 TEXT NOT NULL DEFAULT '',
                birthday TEXT NOT NULL DEFAULT '',
                mobile_phone TEXT NOT NULL DEFAULT '',
                memo TEXT NOT NULL DEFAULT '',
                memo2 TEXT NOT NULL DEFAULT '',
                created_at DATETIME DEFAULT CURRENT_TIMESTAMP
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE characters (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                account_id INTEGER NOT NULL,
                name TEXT UNIQUE NOT NULL,
                job INTEGER NOT NULL DEFAULT 0,
                sex INTEGER NOT NULL DEFAULT 0,
                hair INTEGER NOT NULL DEFAULT 0,
                level INTEGER NOT NULL DEFAULT 1,
                map TEXT NOT NULL DEFAULT '0',
                x INTEGER NOT NULL DEFAULT 289,
                y INTEGER NOT NULL DEFAULT 618,
                hp INTEGER NOT NULL DEFAULT 100,
                mp INTEGER NOT NULL DEFAULT 100,
                exp INTEGER NOT NULL DEFAULT 0,
                gold INTEGER NOT NULL DEFAULT 0,
                selected INTEGER NOT NULL DEFAULT 0,
                FOREIGN KEY (account_id) REFERENCES accounts(id)
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE character_items (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                character_id INTEGER NOT NULL,
                slot_type INTEGER NOT NULL,
                slot_index INTEGER NOT NULL,
                item_data BLOB,
                UNIQUE(character_id, slot_type, slot_index),
                FOREIGN KEY (character_id) REFERENCES characters(id)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX index_characters_account_id ON characters(account_id)")
        db.execSQL("CREATE INDEX index_character_items_character_id ON character_items(character_id)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        throw SQLiteException(
            "No non-destructive Mir2 database migration is defined from $oldVersion to $newVersion"
        )
    }

    override fun onDowngrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        throw SQLiteException("Mir2 database downgrade is not supported: $oldVersion to $newVersion")
    }

    companion object {
        const val DATABASE_NAME = "mir2.db"
        const val DATABASE_VERSION = 1
    }
}

data class AccountRegistrationFields(
    val userName: String = "",
    val ssNo: String = "",
    val phone: String = "",
    val quiz: String = "",
    val answer: String = "",
    val email: String = "",
    val quiz2: String = "",
    val answer2: String = "",
    val birthday: String = "",
    val mobilePhone: String = "",
    val memo: String = "",
    val memo2: String = ""
)

data class Mir2AccountRecord(
    val id: Long,
    val username: String,
    val passwordHash: String,
    val registration: AccountRegistrationFields
)

data class Mir2CharacterRecord(
    val id: Long,
    val accountId: Long,
    val name: String,
    val job: Int,
    val sex: Int,
    val hair: Int,
    val level: Int,
    val map: String,
    val x: Int,
    val y: Int,
    val hp: Int,
    val mp: Int,
    val exp: Long,
    val gold: Long,
    val selected: Boolean
)

/** Repository methods are intended to be invoked only by Mir2DatabaseWriter. */
class Mir2DatabaseRepository(private val helper: Mir2DatabaseHelper) : AutoCloseable {
    fun createAccount(
        username: String,
        passwordHash: String,
        registration: AccountRegistrationFields = AccountRegistrationFields()
    ): Long {
        require(username.isNotBlank()) { "username must not be blank" }
        require(passwordHash.isNotBlank()) { "passwordHash must not be blank" }
        val values = ContentValues().apply {
            put("username", username)
            put("password_hash", passwordHash)
            put("user_name", registration.userName)
            put("ss_no", registration.ssNo)
            put("phone", registration.phone)
            put("quiz", registration.quiz)
            put("answer", registration.answer)
            put("email", registration.email)
            put("quiz2", registration.quiz2)
            put("answer2", registration.answer2)
            put("birthday", registration.birthday)
            put("mobile_phone", registration.mobilePhone)
            put("memo", registration.memo)
            put("memo2", registration.memo2)
        }
        return helper.writableDatabase.insertOrThrow("accounts", null, values)
    }

    fun findAccount(username: String): Mir2AccountRecord? {
        helper.readableDatabase.query(
            "accounts",
            arrayOf(
                "id", "username", "password_hash", "user_name", "ss_no", "phone",
                "quiz", "answer", "email", "quiz2", "answer2", "birthday",
                "mobile_phone", "memo", "memo2"
            ),
            "username = ?",
            arrayOf(username),
            null,
            null,
            null,
            "1"
        ).use { cursor ->
            if (!cursor.moveToFirst()) return null
            return Mir2AccountRecord(
                id = cursor.getLong(0),
                username = cursor.getString(1),
                passwordHash = cursor.getString(2),
                registration = AccountRegistrationFields(
                    userName = cursor.getString(3),
                    ssNo = cursor.getString(4),
                    phone = cursor.getString(5),
                    quiz = cursor.getString(6),
                    answer = cursor.getString(7),
                    email = cursor.getString(8),
                    quiz2 = cursor.getString(9),
                    answer2 = cursor.getString(10),
                    birthday = cursor.getString(11),
                    mobilePhone = cursor.getString(12),
                    memo = cursor.getString(13),
                    memo2 = cursor.getString(14)
                )
            )
        }
    }

    fun updateAccountPassword(username: String, passwordHash: String): Boolean {
        require(username.isNotBlank()) { "username must not be blank" }
        require(passwordHash.isNotBlank()) { "passwordHash must not be blank" }
        val changed = helper.writableDatabase.update(
            "accounts",
            ContentValues().apply { put("password_hash", passwordHash) },
            "username = ?",
            arrayOf(username)
        )
        return changed == 1
    }

    fun updateAccountInfo(
        username: String,
        passwordHash: String,
        registration: AccountRegistrationFields
    ): Boolean {
        require(username.isNotBlank()) { "username must not be blank" }
        require(passwordHash.isNotBlank()) { "passwordHash must not be blank" }
        val values = ContentValues().apply {
            put("password_hash", passwordHash)
            put("user_name", registration.userName)
            put("ss_no", registration.ssNo)
            put("phone", registration.phone)
            put("quiz", registration.quiz)
            put("answer", registration.answer)
            put("email", registration.email)
            put("quiz2", registration.quiz2)
            put("answer2", registration.answer2)
            put("birthday", registration.birthday)
            put("mobile_phone", registration.mobilePhone)
            put("memo", registration.memo)
            put("memo2", registration.memo2)
        }
        val changed = helper.writableDatabase.update(
            "accounts",
            values,
            "username = ?",
            arrayOf(username)
        )
        return changed == 1
    }

    fun createCharacter(accountId: Long, name: String, job: Int, sex: Int, hair: Int): Long {
        require(accountId > 0L) { "accountId must be positive" }
        require(name.isNotBlank()) { "character name must not be blank" }
        val values = ContentValues().apply {
            put("account_id", accountId)
            put("name", name)
            put("job", job)
            put("sex", sex)
            put("hair", hair)
        }
        return helper.writableDatabase.insertOrThrow("characters", null, values)
    }

    fun listCharacters(accountId: Long): List<Mir2CharacterRecord> {
        require(accountId > 0L) { "accountId must be positive" }
        val result = ArrayList<Mir2CharacterRecord>()
        helper.readableDatabase.query(
            "characters",
            CHARACTER_COLUMNS,
            "account_id = ?",
            arrayOf(accountId.toString()),
            null,
            null,
            "id ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) result += cursor.toCharacterRecord()
        }
        return result
    }

    fun deleteCharacter(accountId: Long, characterId: Long): Boolean {
        require(accountId > 0L && characterId > 0L)
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            val belongsToAccount = db.query(
                "characters",
                arrayOf("id"),
                "id = ? AND account_id = ?",
                arrayOf(characterId.toString(), accountId.toString()),
                null,
                null,
                null,
                "1"
            ).use { it.moveToFirst() }
            if (!belongsToAccount) {
                db.setTransactionSuccessful()
                return false
            }
            db.delete(
                "character_items",
                "character_id = ?",
                arrayOf(characterId.toString())
            )
            val deleted = db.delete(
                "characters",
                "id = ? AND account_id = ?",
                arrayOf(characterId.toString(), accountId.toString())
            )
            check(deleted == 1) { "owned character disappeared during delete transaction" }
            db.setTransactionSuccessful()
            return true
        } finally {
            db.endTransaction()
        }
    }

    fun selectCharacter(accountId: Long, characterId: Long) {
        require(accountId > 0L && characterId > 0L)
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            db.update(
                "characters",
                ContentValues().apply { put("selected", 0) },
                "account_id = ?",
                arrayOf(accountId.toString())
            )
            val changed = db.update(
                "characters",
                ContentValues().apply { put("selected", 1) },
                "id = ? AND account_id = ?",
                arrayOf(characterId.toString(), accountId.toString())
            )
            check(changed == 1) { "character does not belong to account" }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun updateCharacterPosition(characterId: Long, map: String, x: Int, y: Int) {
        require(characterId > 0L) { "characterId must be positive" }
        require(map.isNotBlank()) { "map must not be blank" }
        val changed = helper.writableDatabase.update(
            "characters",
            ContentValues().apply {
                put("map", map)
                put("x", x)
                put("y", y)
            },
            "id = ?",
            arrayOf(characterId.toString())
        )
        check(changed == 1) { "character does not exist" }
    }

    override fun close() = helper.close()

    private fun Cursor.toCharacterRecord() = Mir2CharacterRecord(
        id = getLong(0),
        accountId = getLong(1),
        name = getString(2),
        job = getInt(3),
        sex = getInt(4),
        hair = getInt(5),
        level = getInt(6),
        map = getString(7),
        x = getInt(8),
        y = getInt(9),
        hp = getInt(10),
        mp = getInt(11),
        exp = getLong(12),
        gold = getLong(13),
        selected = getInt(14) != 0
    )

    companion object {
        private val CHARACTER_COLUMNS = arrayOf(
            "id", "account_id", "name", "job", "sex", "hair", "level",
            "map", "x", "y", "hp", "mp", "exp", "gold", "selected"
        )
    }
}

/**
 * Serializes every account/character database operation on one bounded writer.
 * close() returns immediately; the private SQLite handle is closed after all
 * accepted commands have drained, without blocking Android's main thread.
 */
class Mir2DatabaseWriter(
    context: Context,
    queueCapacity: Int
) : AutoCloseable {
    private val repository = Mir2DatabaseRepository(Mir2DatabaseHelper(context))
    private val writer = SerialDatabaseExecutor(queueCapacity, "Mir2DBWriter")
    private val closing = AtomicBoolean(false)
    private val closeCompletion = CompletableFuture<Unit>()

    fun createAccount(
        username: String,
        passwordHash: String,
        registration: AccountRegistrationFields = AccountRegistrationFields()
    ): CompletableFuture<Long> = submit {
        it.createAccount(username, passwordHash, registration)
    }

    fun findAccount(username: String): CompletableFuture<Mir2AccountRecord?> = submit {
        it.findAccount(username)
    }

    fun createAccountFromLegacyRegistration(
        registration: LegacyRegistrationData,
        passwordHash: String
    ): CompletableFuture<Long> {
        val username = registration.entry.account.lowercase(Locale.ROOT)
        return createAccount(username, passwordHash, registration.toAccountRegistrationFields())
    }

    fun updateAccountFromLegacyRegistration(
        username: String,
        registration: LegacyRegistrationData,
        passwordHash: String
    ): CompletableFuture<Boolean> {
        if (!registration.entry.account.equals(username, ignoreCase = true)) {
            return CompletableFuture<Boolean>().also {
                it.completeExceptionally(IllegalArgumentException("registration account does not match authenticated account"))
            }
        }
        return updateAccountInfo(username, passwordHash, registration.toAccountRegistrationFields())
    }

    fun updateAccountPassword(
        username: String,
        passwordHash: String
    ): CompletableFuture<Boolean> = submit {
        it.updateAccountPassword(username, passwordHash)
    }

    fun updateAccountInfo(
        username: String,
        passwordHash: String,
        registration: AccountRegistrationFields
    ): CompletableFuture<Boolean> = submit {
        it.updateAccountInfo(username, passwordHash, registration)
    }

    fun createCharacter(
        accountId: Long,
        name: String,
        job: Int,
        sex: Int,
        hair: Int
    ): CompletableFuture<Long> = submit {
        it.createCharacter(accountId, name, job, sex, hair)
    }

    fun listCharacters(accountId: Long): CompletableFuture<List<Mir2CharacterRecord>> = submit {
        it.listCharacters(accountId)
    }

    fun deleteCharacter(accountId: Long, characterId: Long): CompletableFuture<Boolean> = submit {
        it.deleteCharacter(accountId, characterId)
    }

    fun selectCharacter(accountId: Long, characterId: Long): CompletableFuture<Unit> = submit {
        it.selectCharacter(accountId, characterId)
    }

    fun updateCharacterPosition(
        characterId: Long,
        map: String,
        x: Int,
        y: Int
    ): CompletableFuture<Unit> = submit {
        it.updateCharacterPosition(characterId, map, x, y)
    }

    private fun <T> submit(operation: (Mir2DatabaseRepository) -> T): CompletableFuture<T> {
        if (closing.get()) {
            return CompletableFuture<T>().also {
                it.completeExceptionally(DatabaseExecutorClosedException())
            }
        }
        return writer.submit(Callable {
            writer.assertWorkerThread()
            operation(repository)
        })
    }

    fun closeAsync(): CompletableFuture<Unit> {
        if (closing.compareAndSet(false, true)) {
            writer.close()
            Thread({
                try {
                    check(writer.awaitTermination(Long.MAX_VALUE, TimeUnit.NANOSECONDS)) {
                        "database writer terminated unexpectedly"
                    }
                    repository.close()
                    closeCompletion.complete(Unit)
                } catch (error: Throwable) {
                    closeCompletion.completeExceptionally(error)
                }
            }, "Mir2DBClose").apply {
                isDaemon = true
                start()
            }
        }
        return closeCompletion
    }

    override fun close() {
        closeAsync()
    }
}
