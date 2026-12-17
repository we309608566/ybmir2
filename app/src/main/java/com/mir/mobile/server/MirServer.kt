package com.mir.mobile.server

import com.mir.mobile.network.PacketCodec
import java.io.Closeable
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicBoolean

/** Loopback-only server worker. Client and server exchange bytes only. */
class MirServer(private val port:Int=7000):Closeable {
    private val running=AtomicBoolean(false)
    private var server:ServerSocket?=null
    fun start() {
        if(!running.compareAndSet(false,true))return
        Thread({
            try {
                server=ServerSocket(port,16,java.net.InetAddress.getByName("127.0.0.1"))
                while(running.get()) {
                    val client=server!!.accept()
                    Thread({ client.use { socket ->
                        val input=socket.getInputStream(); val output=socket.getOutputStream(); val buf=ByteArray(8192)
                        val decoder=PacketCodec.Decoder()
                        while(running.get()) {
                            val n=input.read(buf); if(n<0)break
                            decoder.feed(buf.copyOf(n)).forEach { packet ->
                                // Packet IDs and payload serializers are added from Shared source definitions.
                                if(packet.index==0) output.write(PacketCodec.encode(0,byteArrayOf()))
                            }
                        }
                    }},"MirServer-Client").apply{isDaemon=true;start()}
                }
            } catch(_:Exception) { } finally { running.set(false) }
        },"MirServer-Accept").apply{isDaemon=true;start()}
    }
    override fun close(){running.set(false);runCatching{server?.close()}}
}