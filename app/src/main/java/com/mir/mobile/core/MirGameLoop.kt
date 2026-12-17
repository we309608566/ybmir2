package com.mir.mobile.core

import android.content.Context
import android.opengl.GLSurfaceView
import com.mir.mobile.network.MirNetwork
import com.mir.mobile.network.ServerPacketId
import com.mir.mobile.scenes.LoginScene
import com.mir.mobile.scenes.SelectScene
import com.mir.mobile.scenes.CharacterEntry
import com.mir.mobile.server.MirServer
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean

class MirGameLoop(context:Context) {
    private val running=AtomicBoolean(false)
    private val server=MirServer()
    private val network=MirNetwork()
    private val login=LoginScene(network)
    private val renderer=RenderDevice { batch -> frame(batch) }
    val view=GLSurfaceView(context).apply {
        setEGLContextClientVersion(2)
        setRenderer(renderer)
        renderMode=GLSurfaceView.RENDERMODE_CONTINUOUSLY
    }
    init { MirScene.activeScene=login }
    fun start(){if(running.compareAndSet(false,true)){server.start();network.connect()}}

    /** Runs packet/state updates and scene drawing on the GL thread. */
    private fun frame(batch:SpriteBatch) {
        if(!running.get())return
        network.process { packet ->
            when(packet.index) {
                ServerPacketId.CONNECTED -> login.onConnected()
                ServerPacketId.CLIENT_VERSION ->
                    if(packet.payload.isNotEmpty()&&packet.payload[0].toInt()==1) login.onVersionAccepted()
                    else login.onLoginFailed()
                ServerPacketId.LOGIN ->
                    if(packet.payload.isNotEmpty()&&packet.payload[0].toInt()!=0) login.onLoginFailed()
                ServerPacketId.LOGIN_SUCCESS -> {
                    val chars=decodeCharacters(packet.payload)
                    login.onLoginSuccess(chars)
                    MirScene.activeScene=SelectScene(chars)
                }
            }
        }
        val scene=MirScene.activeScene ?: return
        val now=System.currentTimeMillis()
        scene.update(now)
        scene.draw(batch)
    }

    private fun decodeCharacters(bytes:ByteArray):List<CharacterEntry> {
        val b=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        require(b.remaining()>=4)
        val count=b.int
        require(count in 0..16)
        fun readString():String {
            var length=0
            var shift=0
            while(true) {
                require(b.hasRemaining()&&shift<35)
                val v=b.get().toInt() and 255
                length=length or ((v and 127) shl shift)
                if(v and 128==0)break
                shift+=7
            }
            require(length>=0&&length<=b.remaining())
            val data=ByteArray(length)
            b.get(data)
            return String(data,Charsets.UTF_8)
        }
        return List(count) {
            require(b.remaining()>=16) { "Truncated character entry" }
            val index=b.int
            val name=readString()
            require(b.remaining()>=12) { "Truncated character metadata" }
            val level=b.short.toInt() and 65535
            val clazz=b.get().toInt() and 255
            val gender=b.get().toInt() and 255
            b.long
            CharacterEntry(index,name,clazz,gender,level)
        }.also { require(!b.hasRemaining()) { "Unexpected trailing character packet data" } }
    }

    fun stop(){running.set(false)}
    fun release(){network.close();server.close()}
}