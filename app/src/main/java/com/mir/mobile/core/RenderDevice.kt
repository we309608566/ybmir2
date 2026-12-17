package com.mir.mobile.core

import android.graphics.Bitmap
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import com.mir.mobile.graphics.GpuTextureCache
import com.mir.mobile.graphics.Libraries
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/** GLES2 compositor: logical-size L1 floor, L2 scene and L3 light FBOs. */
class RenderDevice(private val onFrame:(SpriteBatch)->Unit={}): GLSurfaceView.Renderer {
    data class Surface(val texture:Int,val framebuffer:Int,val width:Int,val height:Int)
    private val surfaces=mutableMapOf<Int,Surface>()
    private val batch=SpriteBatch()
    // Texture names are valid only for the current EGL context and are owned by this renderer.
    private val gpuTextures=GpuTextureCache()
    private val viewport=LogicalViewport()
    private var viewRect=ViewportRect(0,0,1,1,1f)
    var width=1; private set
    var height=1; private set

    override fun onSurfaceCreated(gl:GL10?,config:EGLConfig?) {
        // A newly-created EGL context invalidates every previous texture/FBO/program name.
        surfaces.clear()
        gpuTextures.onContextLost()
        batch.onContextLost()
        GLES20.glClearColor(0f,0f,0f,1f)
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        batch.create()
    }

    override fun onSurfaceChanged(gl:GL10?,w:Int,h:Int) {
        width=w.coerceAtLeast(1)
        height=h.coerceAtLeast(1)
        viewRect=viewport.calculate(width,height)
        listOf(1,2,3).forEach { createSurface(it,CanvasSpec.DESIGN_WIDTH,CanvasSpec.DESIGN_HEIGHT) }
        bindMain()
    }

    override fun onDrawFrame(gl:GL10?) {
        // Each logical layer is rendered independently at the fixed design resolution.
        bindLayer(1); clear(0f,0f,0f,0f)
        bindLayer(2); clear(0f,0f,0f,0f)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA,GLES20.GL_ONE_MINUS_SRC_ALPHA)
        onFrame(batch)
        bindLayer(3); clear(0f,0f,0f,0f)
        // Lighting draw commands can be added here without contaminating the scene FBO.

        bindMain()
        clear(0f,0f,0f,1f)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA,GLES20.GL_ONE_MINUS_SRC_ALPHA)
        listOf(1,2,3).forEach { id ->
            surfaces[id]?.let { s ->
                batch.draw(s.texture,viewRect.x.toFloat(),viewRect.y.toFloat(),
                    viewRect.width.toFloat(),viewRect.height.toFloat(),width,height)
            }
        }
        GLES20.glDisable(GLES20.GL_BLEND)
    }

    fun createSurface(id:Int,w:Int,h:Int):Surface {
        require(w>0&&h>0)
        surfaces[id]?.let(::deleteSurface)
        val tex=IntArray(1)
        GLES20.glGenTextures(1,tex,0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D,tex[0])
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_MIN_FILTER,GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_MAG_FILTER,GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_WRAP_S,GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_WRAP_T,GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D,0,GLES20.GL_RGBA,w,h,0,GLES20.GL_RGBA,GLES20.GL_UNSIGNED_BYTE,null)
        val fbo=IntArray(1)
        GLES20.glGenFramebuffers(1,fbo,0)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER,fbo[0])
        GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER,GLES20.GL_COLOR_ATTACHMENT0,GLES20.GL_TEXTURE_2D,tex[0],0)
        check(GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER)==GLES20.GL_FRAMEBUFFER_COMPLETE) { "FBO incomplete for layer $id" }
        GLES20.glViewport(0,0,w,h)
        GLES20.glClearColor(0f,0f,0f,0f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        return Surface(tex[0],fbo[0],w,h).also { surfaces[id]=it; bindMain() }
    }

    fun bindLayer(id:Int) {
        val s=checkNotNull(surfaces[id]) { "Unknown render layer $id" }
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER,s.framebuffer)
        GLES20.glViewport(0,0,s.width,s.height)
    }
    fun bindMain() {
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER,0)
        GLES20.glViewport(0,0,width,height)
    }
    fun clear(r:Float=0f,g:Float=0f,b:Float=0f,a:Float=1f) {
        GLES20.glClearColor(r,g,b,a)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
    }
    /**
     * Uploads a decoded CPU bitmap once per stable asset key. Must be called from the GL
     * thread; the bitmap remains owned by the asset provider/cache and is never recycled here.
     */
    fun textureForBitmap(textureKey:String,bitmap:Bitmap):Int {
        require(textureKey.isNotBlank())
        gpuTextures.get(textureKey)?.let { return it }
        val t=IntArray(1)
        GLES20.glGenTextures(1,t,0)
        check(t[0]!=0) { "Unable to allocate GL texture for $textureKey" }
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D,t[0])
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_MIN_FILTER,GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_MAG_FILTER,GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_WRAP_S,GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D,GLES20.GL_TEXTURE_WRAP_T,GLES20.GL_CLAMP_TO_EDGE)
        try {
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D,0,bitmap,0)
            gpuTextures.put(textureKey,t[0])
            return t[0]
        } catch (failure:Throwable) {
            GLES20.glDeleteTextures(1,t,0)
            throw failure
        }
    }

    /** Deletes cached texture names. Invoke only while this EGL context is current. */
    fun clearAssetTextures() {
        gpuTextures.clear { texture -> GLES20.glDeleteTextures(1,intArrayOf(texture),0) }
    }

    /**
     * Resolve/decode asynchronously, then upload and draw only on the GL frame thread.
     * WIL frame x/y values are origin offsets; each decoded bitmap is already one frame.
     * Returns false while the asset is pending or if its metadata/pixels are inconsistent.
     */
    fun drawAsset(
        libraries:Libraries, libId:String, action:Int, frameIndex:Int,
        x:Float, y:Float, alpha:Float=1f
    ):Boolean {
        val resolved = libraries.resolveSprite(libId, action, frameIndex) ?: return false
        val bitmap = libraries.bitmap(libId, action, frameIndex) ?: return false
        val frame = resolved.frame
        if (bitmap.isRecycled || frame.w <= 0 || frame.h <= 0 ||
            bitmap.width != frame.w || bitmap.height != frame.h) return false
        val texture = textureForBitmap(frame.textureKey, bitmap)
        batch.draw(texture, x + frame.x, y + frame.y, frame.w.toFloat(), frame.h.toFloat(),
            CanvasSpec.DESIGN_WIDTH, CanvasSpec.DESIGN_HEIGHT, alpha)
        return true
    }

    fun cachedAssetTextureCount():Int = gpuTextures.size()
    fun setBlend(mode:Int,rate:Float=1f) {
        GLES20.glEnable(GLES20.GL_BLEND)
        when(mode) {
            0->GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA,GLES20.GL_ONE_MINUS_SRC_ALPHA)
            1->GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA,GLES20.GL_ONE)
            else->GLES20.glBlendFunc(GLES20.GL_ONE,GLES20.GL_ONE_MINUS_SRC_ALPHA)
        }
    }
    private fun deleteSurface(s:Surface) {
        GLES20.glDeleteFramebuffers(1,intArrayOf(s.framebuffer),0)
        GLES20.glDeleteTextures(1,intArrayOf(s.texture),0)
    }
    fun release() {
        surfaces.values.toList().forEach(::deleteSurface)
        surfaces.clear()
        batch.release()
    }
}