package com.mir.mobile.network

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Crystal Shared/Packet.cs framing: uint16 length, int16 packet index, payload. */
data class WirePacket(val index:Int,val payload:ByteArray)
object PacketCodec {
    fun encode(index:Int,payload:ByteArray):ByteArray {
        val length=4+payload.size
        require(length<=65535)
        return ByteBuffer.allocate(length).order(ByteOrder.LITTLE_ENDIAN).putShort(length.toShort()).putShort(index.toShort()).put(payload).array()
    }
    class Decoder {
        private var pending=ByteArray(0)
        @Synchronized fun feed(bytes:ByteArray):List<WirePacket> {
            pending+=bytes
            val out=mutableListOf<WirePacket>(); var offset=0
            while(pending.size-offset>=4) {
                val b=ByteBuffer.wrap(pending,offset,2).order(ByteOrder.LITTLE_ENDIAN)
                val len=b.short.toInt() and 0xffff
                if(len<4) { pending=ByteArray(0); throw IllegalArgumentException("Invalid packet length $len") }
                if(pending.size-offset<len)break
                val p=ByteBuffer.wrap(pending,offset,len).order(ByteOrder.LITTLE_ENDIAN)
                p.short; val id=p.short.toInt()
                val payload=ByteArray(len-4); p.get(payload); out+=WirePacket(id,payload); offset+=len
            }
            pending=pending.copyOfRange(offset,pending.size)
            return out
        }
    }
}
