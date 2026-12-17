package com.mir.mobile.network

import java.io.Closeable
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean

class MirNetwork(private val host:String="127.0.0.1",private val port:Int=7000):Closeable {
    private val running=AtomicBoolean(false)
    private val incoming=ConcurrentLinkedQueue<WirePacket>()
    private val outgoing=ConcurrentLinkedQueue<ByteArray>()
    @Volatile private var socket:Socket?=null
    fun connect() {
        if(!running.compareAndSet(false,true))return
        Thread({
            var attempts=0
            while(running.get()&&attempts<20) {
                try {
                    val s=Socket(); s.connect(InetSocketAddress(host,port),5000); s.soTimeout=100; socket=s
                    val decoder=PacketCodec.Decoder(); val input=s.getInputStream(); val buf=ByteArray(8192)
                    while(running.get()&&!s.isClosed) {
                        while(true) { val out=outgoing.poll()?:break; s.getOutputStream().write(out) }
                        try { val n=input.read(buf); if(n<0)break; decoder.feed(buf.copyOf(n)).forEach(incoming::offer) } catch(_:java.net.SocketTimeoutException) { /* poll outgoing queue */ }
                    }
                } catch(_:Exception) { attempts++; if(running.get())Thread.sleep(5000) }
                finally { runCatching { socket?.close() }; socket=null }
            }
            running.set(false)
        },"MirNetwork-IO").apply { isDaemon=true; start() }
    }
    fun send(index:Int,payload:ByteArray=byteArrayOf()) { outgoing.offer(PacketCodec.encode(index,payload)) }
    fun process(dispatch:(WirePacket)->Unit) { while(true) dispatch(incoming.poll()?:break) }
    override fun close() { running.set(false); runCatching { socket?.close() } }
}