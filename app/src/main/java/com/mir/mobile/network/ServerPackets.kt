package com.mir.mobile.network

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** First-stage incoming packet payload decoders aligned to Shared/ServerPackets.cs. */
object ServerPackets {
    data class Version(val accepted:Boolean)
    data class LoginResult(val code:Int)
    fun connected(payload:ByteArray){require(payload.isEmpty())}
    fun clientVersion(payload:ByteArray):Version { require(payload.size==1);return Version(payload[0].toInt()==1) }
    fun login(payload:ByteArray):LoginResult { require(payload.size==1);return LoginResult(payload[0].toInt() and 255) }
    fun startGame(payload:ByteArray):Pair<Int,Int> { require(payload.size==5);val b=ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN);return (b.get().toInt() and 255) to b.int }
}