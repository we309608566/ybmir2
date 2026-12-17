package com.mir.mobile.core

import android.content.Context
import android.opengl.GLSurfaceView
import com.mir.mobile.network.MirNetwork
import com.mir.mobile.server.MirServer
import java.util.concurrent.atomic.AtomicBoolean

class MirGameLoop(context:Context) {
    private val renderer=RenderDevice()
    val view=GLSurfaceView(context).apply {
        setEGLContextClientVersion(2)
        setRenderer(renderer)
        renderMode=GLSurfaceView.RENDERMODE_CONTINUOUSLY
    }
    private val running=AtomicBoolean(false)
    private val server=MirServer()
    private val network=MirNetwork()
    private val batch=SpriteBatch()
    fun start(){ if(running.compareAndSet(false,true)){server.start();network.connect()} }
    fun stop(){running.set(false)}
    fun release(){network.close();server.close();renderer.release()}
}