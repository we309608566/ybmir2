package com.mir.mobile.core

import android.opengl.GLES20
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/**
 * GLES2 textured quad renderer. Logical coordinates are top-left-origin; the
 * 1024-wide design canvas is letterboxed by LogicalViewport before draw calls.
 */
class SpriteBatch {
    private var program=0
    private var positionHandle=0
    private var uvHandle=0
    private var samplerHandle=0
    private var alphaHandle=0
    private val vertices:FloatBuffer=ByteBuffer.allocateDirect(6*4*4).order(ByteOrder.nativeOrder()).asFloatBuffer()

    fun create() {
        if(program!=0)return
        val vertex="""
            attribute vec2 aPosition;
            attribute vec2 aUv;
            varying vec2 vUv;
            void main(){ gl_Position=vec4(aPosition,0.0,1.0); vUv=aUv; }
        """.trimIndent()
        val fragment="""
            precision mediump float;
            varying vec2 vUv;
            uniform sampler2D uTexture;
            uniform float uAlpha;
            void main(){ vec4 c=texture2D(uTexture,vUv); gl_FragColor=vec4(c.rgb,c.a*uAlpha); }
        """.trimIndent()
        val vs=compile(GLES20.GL_VERTEX_SHADER,vertex)
        val fs=compile(GLES20.GL_FRAGMENT_SHADER,fragment)
        program=GLES20.glCreateProgram()
        GLES20.glAttachShader(program,vs);GLES20.glAttachShader(program,fs);GLES20.glLinkProgram(program)
        val status=IntArray(1);GLES20.glGetProgramiv(program,GLES20.GL_LINK_STATUS,status,0)
        if(status[0]==0){val log=GLES20.glGetProgramInfoLog(program);GLES20.glDeleteProgram(program);program=0;error("SpriteBatch link failed: $log")}
        GLES20.glDeleteShader(vs);GLES20.glDeleteShader(fs)
        positionHandle=GLES20.glGetAttribLocation(program,"aPosition")
        uvHandle=GLES20.glGetAttribLocation(program,"aUv")
        samplerHandle=GLES20.glGetUniformLocation(program,"uTexture")
        alphaHandle=GLES20.glGetUniformLocation(program,"uAlpha")
    }
    fun draw(texture:Int,x:Float,y:Float,w:Float,h:Float,screenW:Int,screenH:Int,alpha:Float=1f) {
        if(program==0)create()
        val l=x/screenW*2f-1f; val r=(x+w)/screenW*2f-1f
        val t=1f-y/screenH*2f; val b=1f-(y+h)/screenH*2f
        vertices.clear()
        vertices.put(floatArrayOf(l,t,0f,0f,r,t,1f,0f,l,b,0f,1f,l,b,0f,1f,r,t,1f,0f,r,b,1f,1f))
        vertices.position(0)
        GLES20.glUseProgram(program)
        vertices.position(0);GLES20.glEnableVertexAttribArray(positionHandle)
        GLES20.glVertexAttribPointer(positionHandle,2,GLES20.GL_FLOAT,false,16,vertices)
        vertices.position(2);GLES20.glEnableVertexAttribArray(uvHandle)
        GLES20.glVertexAttribPointer(uvHandle,2,GLES20.GL_FLOAT,false,16,vertices)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);GLES20.glBindTexture(GLES20.GL_TEXTURE_2D,texture)
        GLES20.glUniform1i(samplerHandle,0);GLES20.glUniform1f(alphaHandle,alpha.coerceIn(0f,1f))
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES,0,6)
        GLES20.glDisableVertexAttribArray(positionHandle);GLES20.glDisableVertexAttribArray(uvHandle)
    }
    /** Called only after EGL reports a newly created context; old GL names are no longer valid. */
    fun onContextLost(){program=0;positionHandle=0;uvHandle=0;samplerHandle=0;alphaHandle=0}
    fun release(){if(program!=0){GLES20.glDeleteProgram(program);program=0}}
    private fun compile(type:Int,source:String):Int {
        val shader=GLES20.glCreateShader(type);GLES20.glShaderSource(shader,source);GLES20.glCompileShader(shader)
        val status=IntArray(1);GLES20.glGetShaderiv(shader,GLES20.GL_COMPILE_STATUS,status,0)
        if(status[0]==0){val log=GLES20.glGetShaderInfoLog(shader);GLES20.glDeleteShader(shader);error("Shader compile failed: $log")}
        return shader
    }
}