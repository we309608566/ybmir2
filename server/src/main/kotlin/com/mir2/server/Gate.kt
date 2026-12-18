package com.mir2.server

import com.mir2.shared.Protocol
import com.mir2.shared.MovementCodec
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.nio.ByteBuffer
import java.nio.channels.SocketChannel

class Gate(private val dbWorld: World) {
    fun handle(channel: SocketChannel, session: World.Session, frame: Protocol.Frame) {
        when (frame.command) {
            Protocol.Command.LOGIN -> {
                val input = DataInputStream(frame.payload.inputStream())
                val account = readString(input)
                val password = readString(input)
                readString(input) // client version
                if (dbWorld.login(session, account, password)) {
                    send(channel, Protocol.Command.LOGIN_OK, frame.sequence, stringPayload("1", "比奇"))
                } else send(channel, Protocol.Command.ERROR, frame.sequence, stringPayload("账号或密码错误"))
            }
            Protocol.Command.REGISTER -> {
                val input = DataInputStream(frame.payload.inputStream())
                val account = readString(input)
                val password = readString(input)
                if (dbWorld.registerAccount(account, password)) {
                    send(channel, Protocol.Command.REGISTER_OK, frame.sequence, stringPayload("注册成功，请登录"))
                } else {
                    send(channel, Protocol.Command.ERROR, frame.sequence, stringPayload("注册失败：账号已存在或账号密码不符合要求"))
                }
            }
            Protocol.Command.CHANGE_PASSWORD -> {
                val input = DataInputStream(frame.payload.inputStream())
                val account = readString(input)
                val oldPassword = readString(input)
                val newPassword = readString(input)
                if (dbWorld.changePassword(account, oldPassword, newPassword)) {
                    send(channel, Protocol.Command.CHANGE_PASSWORD_OK, frame.sequence, stringPayload("密码修改成功"))
                } else {
                    send(channel, Protocol.Command.ERROR, frame.sequence, stringPayload("密码修改失败：账号或原密码错误"))
                }
            }
            Protocol.Command.SELECT_SERVER -> {
                val serverId = if (frame.payload.size >= 4) ByteBuffer.wrap(frame.payload).int else -1
                if (serverId != 1) {
                    send(channel, Protocol.Command.ERROR, frame.sequence, stringPayload("服务器编号无效"))
                    return
                }
                val characters = dbWorld.characters(session)
                val selected = characters.firstOrNull()?.let { dbWorld.selectCharacter(session, it.name) }
                send(channel, Protocol.Command.CHARACTER_LIST, frame.sequence, characterListPayload(characters, selected?.name))
            }
            Protocol.Command.CREATE_CHAR -> {
                val input = DataInputStream(frame.payload.inputStream())
                val name = readString(input)
                val job = readString(input)
                val character = dbWorld.createCharacter(session, name, job)
                if (character == null) {
                    send(channel, Protocol.Command.ERROR, frame.sequence, stringPayload("创建角色失败：名称无效、已存在或角色数量已达上限"))
                } else {
                    val characters = dbWorld.characters(session)
                    send(channel, Protocol.Command.CHARACTER_LIST, frame.sequence, characterListPayload(characters, character.name))
                }
            }
            Protocol.Command.SELECT_CHAR -> {
                val input = DataInputStream(frame.payload.inputStream())
                val name = readString(input)
                val character = dbWorld.selectCharacter(session, name)
                if (character == null) send(channel, Protocol.Command.ERROR, frame.sequence, stringPayload("角色不存在"))
                else send(channel, Protocol.Command.SELECT_CHAR, frame.sequence, stringPayload(character.name, character.job, character.level.toString()))
            }
            Protocol.Command.DELETE_CHAR -> {
                val input = DataInputStream(frame.payload.inputStream())
                val name = readString(input)
                if (session.character?.name != name) {
                    send(channel, Protocol.Command.ERROR, frame.sequence, stringPayload("删除失败：当前角色不匹配"))
                } else {
                    val next = dbWorld.deleteCharacter(session, name)
                    val characters = dbWorld.characters(session)
                    send(channel, Protocol.Command.CHARACTER_LIST, frame.sequence, characterListPayload(characters, next?.name))
                }
            }
            Protocol.Command.ENTER_MAP -> {
                val c = session.character
                if (c == null) send(channel, Protocol.Command.ERROR, frame.sequence, stringPayload("尚未选择角色"))
                else {
                    send(channel, Protocol.Command.MAP_INFO, frame.sequence, ByteBuffer.allocate(12).putInt(c.mapId).putInt(c.x).putInt(c.y).array())
                    send(channel, Protocol.Command.PLAYER_LIST, frame.sequence, stringPayload(c.name, c.job, c.level.toString(), "100", "100", "50", "50"))
                    send(channel, Protocol.Command.MAGIC_LIST, frame.sequence, byteArrayOf(0, 0))
                }
            }
            Protocol.Command.MOVE -> {
                try {
                    val request = MovementCodec.decodeRequest(frame.payload)
                    val moved = dbWorld.move(session, request.x, request.y, request.running, request.direction)
                    if (moved == null) {
                        session.character?.let { current ->
                            dbWorld.sendMove(channel, frame.sequence, current.x, current.y)
                        }
                        send(channel, Protocol.Command.ERROR, frame.sequence, stringPayload("移动被拒绝：坐标越界、步长超限、移动过快或关闭的门阻挡"))
                    } else dbWorld.sendMove(channel, frame.sequence, moved.x, moved.y)
                } catch (t: IllegalArgumentException) {
                    session.character?.let { current ->
                        dbWorld.sendMove(channel, frame.sequence, current.x, current.y)
                    }
                    send(channel, Protocol.Command.ERROR, frame.sequence, stringPayload("MOVE 参数无效"))
                }
            }
            Protocol.Command.CHAT -> dbWorld.broadcastChat(frame.sequence, frame.payload)
            Protocol.Command.PING -> send(channel, Protocol.Command.PING, frame.sequence, frame.payload)
            else -> send(channel, Protocol.Command.ERROR, frame.sequence, stringPayload("Unsupported command ${frame.command}"))
        }
    }

    private fun readString(input: DataInputStream): String {
        val length = input.readUnsignedShort()
        val bytes = ByteArray(length)
        input.readFully(bytes)
        return bytes.toString(Charsets.UTF_8)
    }

    private fun characterListPayload(characters: List<Db.Character>, selectedName: String?): ByteArray {
        val selectedIndex = characters.indexOfFirst { it.name == selectedName }
        val out = ByteArrayOutputStream()
        val data = java.io.DataOutputStream(out)
        data.writeShort(characters.size)
        data.writeShort(if (selectedIndex < 0) 0xffff else selectedIndex)
        characters.forEach { character ->
            writeString(data, character.name)
            writeString(data, character.job)
            writeString(data, character.level.toString())
        }
        return out.toByteArray()
    }

    private fun writeString(out: java.io.DataOutputStream, value: String) {
        val bytes = value.toByteArray(Charsets.UTF_8)
        require(bytes.size <= 0xffff)
        out.writeShort(bytes.size)
        out.write(bytes)
    }

    private fun stringPayload(vararg values: String): ByteArray {
        val out = ByteArrayOutputStream()
        values.forEach { value ->
            val bytes = value.toByteArray(Charsets.UTF_8)
            out.write((bytes.size ushr 8) and 0xff)
            out.write(bytes.size and 0xff)
            out.write(bytes)
        }
        return out.toByteArray()
    }

    private fun send(channel: SocketChannel, command: Protocol.Command, sequence: Int, payload: ByteArray) {
        synchronized(channel) {
            val buffer = ByteBuffer.wrap(Protocol.encode(Protocol.Frame(command, sequence, payload)))
            while (buffer.hasRemaining()) channel.write(buffer)
        }
    }
}
