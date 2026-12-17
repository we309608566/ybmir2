package com.mir.mobile.server

import com.mir.mobile.network.PacketCodec
import com.mir.mobile.network.ServerPacketId
import com.mir.mobile.network.ClientPacketId
import com.mir.mobile.network.CrystalPayload
import java.io.Closeable
import java.net.ServerSocket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean

/** Loopback-only mock server. Protocol framing and initial handshake align to Crystal Shared. */
class MirServer(private val port:Int=7000):Closeable {
    private val running=AtomicBoolean(false)
    @Volatile private var server:ServerSocket?=null
    fun start() {
        if(!running.compareAndSet(false,true))return
        Thread({
            try {
                server=ServerSocket(port,16,java.net.InetAddress.getByName("127.0.0.1"))
                while(running.get()) {
                    val client=server!!.accept()
                    Thread({ client.use { socket ->
                        val input=socket.getInputStream();val output=socket.getOutputStream()
                        val decoder=PacketCodec.Decoder();val buf=ByteArray(8192)
                        output.write(PacketCodec.encode(ServerPacketId.CONNECTED,byteArrayOf()))
                        var versionAccepted=false
                        while(running.get()) {
                            val n=input.read(buf);if(n<0)break
                            for(packet in decoder.feed(buf.copyOf(n))) {
                                when(packet.index) {
                                    ClientPacketId.CLIENT_VERSION -> {
                                        versionAccepted=true
                                        output.write(PacketCodec.encode(ServerPacketId.CLIENT_VERSION,CrystalPayload.versionResult(true)))
                                    }
                                    ClientPacketId.LOGIN -> {
                                        if(!versionAccepted) { output.write(PacketCodec.encode(ServerPacketId.LOGIN,CrystalPayload.loginResult(1)));continue }
                                        val (account,password)=readTwoDotNetStrings(packet.payload)
                                        if(account=="demo"&&password=="demo") {
                                            output.write(PacketCodec.encode(ServerPacketId.LOGIN,CrystalPayload.loginResult(0)))
                                            output.write(PacketCodec.encode(ServerPacketId.LOGIN_SUCCESS,CrystalPayload.loginSuccessDemo()))
                                        } else output.write(PacketCodec.encode(ServerPacketId.LOGIN,CrystalPayload.loginResult(2)))
                                    }
                                    ClientPacketId.KEEP_ALIVE -> output.write(PacketCodec.encode(ServerPacketId.KEEP_ALIVE,packet.payload))
                                    ClientPacketId.DISCONNECT -> return@use
                                }
                            }
                        }
                    }},"MirServer-Client").apply{isDaemon=true;start()}
                }
            } catch(_:Exception) { } finally { running.set(false) }
        },"MirServer-Accept").apply{isDaemon=true;start()}
    }
    private fun readTwoDotNetStrings(payload:ByteArray):Pair<String,String> {
        var p=0
        fun readOne():String {
            var length=0;var shift=0
            while(true){require(p<payload.size&&shift<35);val v=payload[p++].toInt() and 255;length=length or ((v and 127) shl shift);if(v and 128==0)break;shift+=7}
            require(length>=0&&p+length<=payload.size)
            return String(payload,p,length,Charsets.UTF_8).also{p+=length}
        }
        return readOne() to readOne()
    }
    override fun close(){running.set(false);runCatching{server?.close()}}
}