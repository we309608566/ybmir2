package com.mir.mobile.network

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** First-stage outgoing packet serializers aligned to Shared/ClientPackets.cs. */
object ClientPackets {
    fun clientVersion(hash:ByteArray=byteArrayOf())=CrystalPayload.clientVersion(hash)
    fun login(account:String,password:String)=CrystalPayload.login(account,password)
    fun startGame(characterIndex:Int)=ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(characterIndex).array()
    fun direction(directionOrdinal:Int)=byteArrayOf(directionOrdinal.toByte())
    fun keepAlive(time:Long)=ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(time).array()
}