package com.mir.mobile.core

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.graphics.Bitmap
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/** OpenGL ES 2.0 surface set: L0 default + L1 floor + L2 scene + L3 light + per-control FBOs. */
class RenderDevice(private val onFrame:()->Unit={}): GLSurfaceView.Renderer {
    data class Surface(val texture:Int,val framebuffer:Int,val width:Int,val height:Int)
    private val surfaces=mutableMapOf<Int,Surface>()
    private val batch=SpriteBatch()
    var width=1; private set
    var height=1; private set
    override fun onSurfaceCreated(gl:GL10?,config:EGLConfig?) {
        GLES20.glClearColor(0f,0f,0f,1f); GLES20.glDisable(GLES20.GL_DEPTH_TEST); batch.create()
    }
    override fun onSurfaceChanged(gl:GL10?,w:Int,h:Int) {
        width=w.coerceAtLeast(1); height=h.coerceAtLeast(1)
        GLES20.glViewport(0,0,width,height)
        listOf(1,2,3).forEach { createSurface(it,width,height) }
    }
    override fun onDrawFrame(gl:GL10?) {
        bindMain()
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        onFrame()
        // L2 scene is composed first; L3 lighting is blended above it.
        surfaces[2]?.let { batch.draw(it.texture,0f,0f,width.toFloat(),height.toFloat(),width,height) }
        surfaces[3]?.let {
            GLES20.glEnable(GLES20.GL_BLEND)
            GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA,GLES20.GL_ONE_MINUS_SRC_ALPHA)
            batch.draw(it.texture,0f,0f,width.toFloat(),height.toFloat(),width,height)
        }
        GLES20.glDisable(GLES20.GL_BLEND)
    }
    fun createSurface(id:Int,w:Int,h:Int):Surface {
        surfaces[id]?.let { deleteSurface(it) }
        val tex=IntArray(1); GLES20.glGenTextures(1,tex,0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D,tex[0])
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_MIN_FILTER,GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_MAG_FILTER,GLES20.GL_LINEAR)
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D,0,GLES20.GL_RGBA,w,h,0,GLES20.GL_RGBA,GLES20.GL_UNSIGNED_BYTE,null)
        val fbo=IntArray(1); GLES20.glGenFramebuffers(1,fbo,0); GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER,fbo[0])
        GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER,GLES20.GL_COLOR_ATTACHMENT0,GLES20.GL_TEXTURE_2D,tex[0],0)
        check(GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER)==GLES20.GL_FRAMEBUFFER_COMPLETE) { "FBO incomplete" }
        GLES20.glViewport(0,0,w,h)
        GLES20.glClearColor(0f,0f,0f,0f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        return Surface(tex[0],fbo[0],w,h).also { surfaces[id]=it; GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER,0) }
    }
    fun bindLayer(id:Int) { val s=checkNotNull(surfaces[id]); GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER,s.framebuffer); GLES20.glViewport(0,0,s.width,s.height) }
    fun bindMain() { GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER,0); GLES20.glViewport(0,0,width,height) }
    fun clear(r:Float=0f,g:Float=0f,b:Float=0f,a:Float=1f) { GLES20.glClearColor(r,g,b,a); GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT) }
    fun textureForBitmap(bitmap:Bitmap):Int { val t=IntArray(1); GLES20.glGenTextures(1,t,0); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D,t[0]); GLUtils.texImage2D(GLES20.GL_TEXTURE_2D,0,bitmap,0); return t[0] }
    fun setBlend(mode:Int,rate:Float=1f) { GLES20.glEnable(GLES20.GL_BLEND); when(mode) { 0->GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA,GLES20.GL_ONE_MINUS_SRC_ALPHA); 1->GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA,GLES20.GL_ONE); else->GLES20.glBlendFunc(GLES20.GL_ONE,GLES20.GL_ONE_MINUS_SRC_ALPHA) } }
    private fun deleteSurface(s:Surface) { GLES20.glDeleteFramebuffers(1,intArrayOf(s.framebuffer),0); GLES20.glDeleteTextures(1,intArrayOf(s.texture),0) }
    fun release() { surfaces.values.forEach(::deleteSurface); surfaces.clear(); batch.release() }
}