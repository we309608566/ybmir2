package com.mir2.server

import com.mir2.shared.Protocol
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
            Protocol.Command.SELECT_SERVER -> {
                val serverId = if (frame.payload.size >= 4) ByteBuffer.wrap(frame.payload).int else -1
                if (serverId != 1) {
                    send(channel, Protocol.Command.ERROR, frame.sequence, stringPayload("服务器编号无效"))
                    return
                }
                val character = dbWorld.selectCharacter(session)
                if (character == null) send(channel, Protocol.Command.ERROR, frame.sequence, stringPayload("角色不存在"))
                else send(channel, Protocol.Command.SELECT_CHAR, frame.sequence, stringPayload(character.name, character.job, character.level.toString()))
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
                if (frame.payload.size < 5) {
                    send(channel, Protocol.Command.ERROR, frame.sequence, stringPayload("MOVE payload too short"))
                } else {
                    val input = ByteBuffer.wrap(frame.payload)
                    val direction = input.get().toInt() and 0xff
                    val x = input.short.toInt()
                    val y = input.short.toInt()
                    val running = frame.payload.size > 5 && frame.payload[5].toInt() != 0
                    if (direction !in 0..7) {
                        send(channel, Protocol.Command.ERROR, frame.sequence, stringPayload("方向参数无效"))
                        return
                    }
                    val moved = dbWorld.move(session, x, y, running)
                    if (moved == null) send(channel, Protocol.Command.ERROR, frame.sequence, stringPayload("角色未进入地图"))
                    else dbWorld.sendMove(channel, frame.sequence, moved.x, moved.y)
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
