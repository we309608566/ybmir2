package com.mir.mobile.core

import android.opengl.GLES20
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/** Sprite batching primitive; texture upload is owned by RenderDevice. */
class SpriteBatch {
    private val vertices:FloatBuffer=ByteBuffer.allocateDirect(6*4*4).order(ByteOrder.nativeOrder()).asFloatBuffer()
    fun quad(x:Float,y:Float,w:Float,h:Float,u0:Float=0f,v0:Float=0f,u1:Float=1f,v1:Float=1f) {
        vertices.clear()
        vertices.put(floatArrayOf(x,y,u0,v0,x+w,y,u1,v0,x,y+h,u0,v1,x,y+h,u0,v1,x+w,y,u1,v0,x+w,y+h,u1,v1))
        vertices.flip()
    }
}