package com.mir2.net

import android.util.Log
import com.mir2.shared.Protocol
import com.mir2.shared.MovementCodec
import com.mir2.shared.CharacterListCodec
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class PlayerInfo(val name: String, val job: String, val level: Int, val hp: Int, val maxHp: Int, val mp: Int, val maxMp: Int)
data class CharacterPreview(val name: String, val job: String, val level: Int, val gender: String = "男")

class LoginFlow(
    private val gate: GateClient,
    private val onState: (State) -> Unit,
    private val onMagicList: (List<com.mir2.ui.MagicSlot>) -> Unit = {},
    private val onPlayerInfo: (PlayerInfo) -> Unit = {},
    private val onMovement: (x: Int, y: Int) -> Unit = { _, _ -> },
    private val onMovementError: (String) -> Unit = {},
    private val onNotice: (String) -> Unit = {}
) {
    enum class State { DISCONNECTED, CONNECTING, LOGIN, SERVER_SELECT, CHARACTER_SELECT, ENTERING, IN_GAME, ERROR }

    @Volatile var state: State = State.DISCONNECTED
        private set
    @Volatile var lastErrorMessage: String? = null
        private set
    @Volatile var mapPosition: MovementCodec.Position? = null
        private set
    @Volatile var mapId: Int = 0
        private set
    @Volatile var characterPreview: CharacterPreview? = null
        private set
    @Volatile var characterList: List<CharacterPreview> = emptyList()
        private set

    fun connectionFailed(error: Throwable) {
        lastErrorMessage = error.message ?: "无法连接服务器"
        Log.e(TAG, "Gate connection unavailable", error)
        state = State.ERROR
        onState(state)
    }

    fun connectAndLogin(account: String = "123456", password: String = "123456") {
        require(account.isNotBlank()) { "账号不能为空" }
        require(password.isNotBlank()) { "密码不能为空" }
        lastErrorMessage = null
        state = State.CONNECTING
        onState(state)
        gate.connect {
            try {
                val payload = ByteArrayOutputStream().also { bytes ->
                    DataOutputStream(bytes).use { out ->
                        writeString(out, account)
                        writeString(out, password)
                        writeString(out, "mir2-android-kotlin-v4")
                    }
                }.toByteArray()
                gate.send(Protocol.Command.LOGIN, payload)
                state = State.LOGIN
                onState(state)
            } catch (t: Throwable) {
                Log.e(TAG, "Login send failed", t)
                state = State.ERROR
                onState(state)
            }
        }
    }

    fun onFrame(frame: Protocol.Frame) {
        when (frame.command) {
            Protocol.Command.LOGIN_OK -> { state = State.SERVER_SELECT; onState(state) }
            Protocol.Command.REGISTER_OK, Protocol.Command.CHANGE_PASSWORD_OK -> {
                val notice = try {
                    val input = java.io.DataInputStream(frame.payload.inputStream())
                    val length = input.readUnsignedShort()
                    val bytes = ByteArray(length)
                    input.readFully(bytes)
                    bytes.toString(Charsets.UTF_8)
                } catch (_: Throwable) {
                    if (frame.command == Protocol.Command.REGISTER_OK) "注册成功" else "密码修改成功"
                }
                onNotice(notice)
            }
            Protocol.Command.CHARACTER_LIST -> {
                try {
                    val decoded = CharacterListCodec.decode(frame.payload)
                    characterList = decoded.characters.map { CharacterPreview(it.name, it.job, it.level, it.gender) }
                    characterPreview = decoded.selected?.let { CharacterPreview(it.name, it.job, it.level, it.gender) }
                    state = State.CHARACTER_SELECT
                } catch (t: Throwable) {
                    Log.e(TAG, "Invalid CHARACTER_LIST payload bytes=${frame.payload.size}", t)
                    characterList = emptyList()
                    characterPreview = null
                    lastErrorMessage = "角色列表数据无效"
                    state = State.ERROR
                }
                onState(state)
            }
            Protocol.Command.SELECT_CHAR -> {
                characterPreview = try {
                    val input = java.io.DataInputStream(frame.payload.inputStream())
                    fun readText(): String {
                        val length = input.readUnsignedShort()
                        val bytes = ByteArray(length)
                        input.readFully(bytes)
                        return bytes.toString(Charsets.UTF_8)
                    }
                    val preview = CharacterPreview(readText(), readText(), readText().toInt(), readText())
                    require(preview.name.isNotBlank() && preview.level >= 0) { "Invalid selected character fields" }
                    require(input.available() == 0) { "Trailing bytes in SELECT_CHAR payload" }
                    preview
                } catch (t: Throwable) {
                    Log.e(TAG, "Invalid SELECT_CHAR payload bytes=${frame.payload.size}", t)
                    null
                }
                val preview = characterPreview
                if (preview == null) {
                    lastErrorMessage = "角色选择响应数据无效"
                    state = State.ERROR
                } else {
                    val index = characterList.indexOfFirst { it.name == preview.name }
                    characterList = if (index >= 0) characterList.toMutableList().also { it[index] = preview }
                        else characterList + preview
                    state = State.CHARACTER_SELECT
                }
                onState(state)
            }
            Protocol.Command.MAP_INFO -> {
                if (frame.payload.size != 12) {
                    lastErrorMessage = "地图信息长度错误"
                    state = State.ERROR
                } else {
                    val buffer = ByteBuffer.wrap(frame.payload).order(ByteOrder.BIG_ENDIAN)
                    mapId = buffer.int
                    mapPosition = MovementCodec.Position(buffer.int, buffer.int)
                    state = State.ENTERING
                }
                onState(state)
            }
            Protocol.Command.PLAYER_LIST -> {
                val info = parsePlayerInfo(frame.payload)
                if (info != null) {
                    onPlayerInfo(info)
                    state = State.IN_GAME
                } else {
                    lastErrorMessage = "玩家初始数据无效"
                    state = State.ERROR
                }
                onState(state)
            }
            Protocol.Command.MAGIC_LIST -> {
                val slots = try {
                    parseMagicList(frame.payload)
                } catch (t: Throwable) {
                    Log.e(TAG, "Invalid MAGIC_LIST payload bytes=${frame.payload.size}", t)
                    emptyList()
                }
                onMagicList(slots)
            }
            Protocol.Command.MOVE -> {
                try {
                    val position = MovementCodec.decodePosition(frame.payload)
                    onMovement(position.x, position.y)
                } catch (t: Throwable) {
                    Log.e(TAG, "Invalid MOVE position payload bytes=${frame.payload.size}", t)
                }
            }
            Protocol.Command.ERROR -> {
                lastErrorMessage = try {
                    val input = java.io.DataInputStream(frame.payload.inputStream())
                    val length = input.readUnsignedShort()
                    val bytes = ByteArray(length)
                    input.readFully(bytes)
                    bytes.toString(Charsets.UTF_8)
                } catch (_: Throwable) { "服务器返回错误" }
                when (state) {
                    State.IN_GAME -> onMovementError(lastErrorMessage ?: "移动请求被拒绝")
                    State.CHARACTER_SELECT -> onNotice(lastErrorMessage ?: "角色操作失败")
                    else -> {
                        state = State.ERROR
                        onState(state)
                    }
                }
            }
            else -> Unit
        }
    }

    fun selectCharacter(name: String) {
        require(name.isNotBlank()) { "角色名称不能为空" }
        gate.send(Protocol.Command.SELECT_CHAR, encodeStrings(name))
    }

    fun createCharacter(name: String, job: String, gender: String = "男") {
        require(name.isNotBlank()) { "角色名称不能为空" }
        require(gender == "男" || gender == "女") { "角色性别无效" }
        sendAccountCommand(Protocol.Command.CREATE_CHAR, encodeStrings(name, job, gender))
    }

    fun deleteCharacter(name: String) {
        require(name.isNotBlank()) { "角色名称不能为空" }
        sendAccountCommand(Protocol.Command.DELETE_CHAR, encodeStrings(name))
    }

    fun register(account: String, password: String) {
        require(account.isNotBlank()) { "账号不能为空" }
        require(account.length <= 32 && password.length in 6..64) { "账号最多32位，密码必须为6-64位" }
        sendAccountCommand(Protocol.Command.REGISTER, encodeStrings(account, password))
    }

    fun changePassword(account: String, oldPassword: String, newPassword: String) {
        require(account.isNotBlank() && oldPassword.isNotBlank()) { "账号和原密码不能为空" }
        require(newPassword.length in 6..64) { "新密码必须为6-64位" }
        sendAccountCommand(Protocol.Command.CHANGE_PASSWORD, encodeStrings(account, oldPassword, newPassword))
    }

    private fun encodeStrings(vararg values: String): ByteArray =
        ByteArrayOutputStream().also { bytes ->
            DataOutputStream(bytes).use { out -> values.forEach { writeString(out, it) } }
        }.toByteArray()

    private fun sendAccountCommand(command: Protocol.Command, payload: ByteArray) {
        onNotice(when (command) {
            Protocol.Command.REGISTER -> "正在注册账号…"
            Protocol.Command.CREATE_CHAR -> "正在创建角色…"
            Protocol.Command.DELETE_CHAR -> "正在删除角色…"
            else -> "正在修改密码…"
        })
        gate.connect {
            try {
                gate.send(command, payload)
            } catch (t: Throwable) {
                connectionFailed(t)
            }
        }
    }

    fun selectServer(serverId: Int = 1) {
        gate.send(Protocol.Command.SELECT_SERVER, ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(serverId).array())
    }

    fun enterMap() { gate.send(Protocol.Command.ENTER_MAP) }

    fun walk(direction: Int, targetX: Int, targetY: Int, running: Boolean) {
        gate.send(Protocol.Command.MOVE, MovementCodec.encodeRequest(
            MovementCodec.Request(direction, targetX, targetY, running)
        ))
    }

    private fun parsePlayerInfo(payload: ByteArray): PlayerInfo? {
        return try {
            val input = java.io.DataInputStream(payload.inputStream())
            fun readText(): String { val length = input.readUnsignedShort(); val bytes = ByteArray(length); input.readFully(bytes); return bytes.toString(Charsets.UTF_8) }
            val info = PlayerInfo(
                readText(), readText(), readText().toInt(), readText().toInt(),
                readText().toInt(), readText().toInt(), readText().toInt()
            )
            require(input.available() == 0) { "Trailing bytes in PLAYER_LIST payload" }
            require(info.level >= 0 && info.hp >= 0 && info.maxHp >= 0 && info.mp >= 0 && info.maxMp >= 0) {
                "Negative player status value"
            }
            info
        } catch (t: Throwable) {
            Log.e(TAG, "Invalid PLAYER_LIST payload bytes=${payload.size}", t)
            null
        }
    }

    private fun parseMagicList(payload: ByteArray): List<com.mir2.ui.MagicSlot> {
        if (payload.size < 2) return emptyList()
        val buffer = ByteBuffer.wrap(payload).order(ByteOrder.BIG_ENDIAN)
        val count = buffer.short.toInt() and 0xffff
        require(count <= 64 && buffer.remaining() == count * 7) {
            "Invalid MAGIC_LIST payload size=${payload.size} count=$count remaining=${buffer.remaining()}"
        }
        return List(count) {
            val id = buffer.short.toInt() and 0xffff
            val handle = buffer.int
            val enabled = buffer.get().toInt() != 0
            com.mir2.ui.MagicSlot(id, handle, enabled)
        }
    }

    private fun writeString(out: DataOutputStream, value: String) {
        val bytes = value.toByteArray(Charsets.UTF_8)
        require(bytes.size <= 65535)
        out.writeShort(bytes.size)
        out.write(bytes)
    }

    companion object { private const val TAG = "Mir2LoginFlow" }
}
