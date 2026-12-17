package com.mir.mobile.network

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Ordinals verified against Crystal Shared/Enums.cs and Shared/Packet.cs. */
object ClientPacketId { const val CLIENT_VERSION=0; const val DISCONNECT=1; const val KEEP_ALIVE=2; const val NEW_ACCOUNT=3; const val CHANGE_PASSWORD=4; const val LOGIN=5; const val NEW_CHARACTER=6; const val DELETE_CHARACTER=7; const val START_GAME=8; const val LOGOUT=9; const val TURN=10; const val WALK=11; const val RUN=12 }
object ServerPacketId { const val CONNECTED=0; const val CLIENT_VERSION=1; const val DISCONNECT=2; const val KEEP_ALIVE=3; const val NEW_ACCOUNT=4; const val CHANGE_PASSWORD=5; const val CHANGE_PASSWORD_BANNED=6; const val LOGIN=7; const val LOGIN_BANNED=8; const val LOGIN_SUCCESS=9; const val NEW_CHARACTER=10; const val NEW_CHARACTER_SUCCESS=11; const val DELETE_CHARACTER=12; const val DELETE_CHARACTER_SUCCESS=13; const val START_GAME=14 }

/** .NET BinaryWriter-compatible UTF-8 strings (7-bit encoded byte length). */
object CrystalPayload {
    fun writeString(value:String):ByteArray {
        val out=ByteArrayOutputStream()
        val data=value.toByteArray(Charsets.UTF_8)
        var n=data.size
        while(n>=0x80){out.write((n and 0x7f) or 0x80);n=n ushr 7}
        out.write(n);out.write(data);return out.toByteArray()
    }
    fun login(account:String,password:String)=writeString(account)+writeString(password)
    fun clientVersion(hash:ByteArray=byteArrayOf()):ByteArray {
        val b=ByteBuffer.allocate(4+hash.size).order(ByteOrder.LITTLE_ENDIAN).putInt(hash.size).put(hash)
        return b.array()
    }
    fun versionResult(ok:Boolean)=byteArrayOf(if(ok)1 else 0)
    fun loginResult(result:Int)=byteArrayOf(result.toByte())
    fun loginSuccessDemo():ByteArray {
        val out=ByteArrayOutputStream()
        out.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(1).array())
        out.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(0).array())
        out.write(writeString("Demo"))
        out.write(ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort(1).array())
        out.write(byteArrayOf(0,0))
        out.write(ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(0L).array())
        return out.toByteArray()
    }
}