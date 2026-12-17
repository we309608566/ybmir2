package com.mir.mobile.graphics

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap

/** .Lib v3 reader aligned to Crystal Client/MirGraphics/MLibrary.cs. */
class MirLibrary(private val file:File) {
    data class ActionFrame(val action:Int,val start:Int,val count:Int,val offset:Int,val effectStart:Int,val effectOffset:Int)
    private val lock=Any()
    @Volatile private var loaded=false
    private var bytes:ByteArray=byteArrayOf()
    private var version=0
    private var frameSeek=0
    private var offsets=IntArray(0)
    val frames=mutableListOf<ActionFrame>()
    private val decoded=ConcurrentHashMap<Int,DecodedImage>()
    val count:Int get()=offsets.size
    fun initialize()= synchronized(lock) {
        if(loaded)return@synchronized
        require(file.isFile) { "Missing library: ${file.absolutePath}" }
        bytes=file.readBytes()
        require(bytes.size>=8) { "Truncated .Lib header" }
        val b=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        version=b.int; require(version>=2) { "Unsupported .Lib version $version" }
        val n=b.int; require(n>=0 && n<=1_000_000) { "Invalid image count $n" }
        frameSeek=if(version>=3){require(b.remaining()>=4);b.int}else 0
        require(b.remaining()>=n*4) { "Truncated index table" }
        offsets=IntArray(n){b.int}
        if(version>=3 && frameSeek>0) readFrames()
        loaded=true
    }
    private fun readFrames() {
        require(frameSeek>=0 && frameSeek+4<=bytes.size) { "Invalid frame table offset" }
        val b=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN); b.position(frameSeek)
        val n=b.int; require(n>=0 && n<=100_000) { "Invalid frame count" }
        // Frame fields are 32-bit integers in Crystal's Frame structure.
        repeat(n) {
            require(b.remaining()>=21) { "Truncated frame record" }
            val action=b.get().toInt() and 255
            frames += ActionFrame(action,b.int,b.int,b.int,b.int,b.int)
        }
    }
    fun checkImage(index:Int):DecodedImage {
        if(!loaded) initialize()
        require(index in offsets.indices) { "Image index $index out of range" }
        return decoded[index] ?: synchronized(lock) {
            decoded[index] ?: run {
                val off=offsets[index]
                require(off>=0 && off+MImage.HEADER_SIZE<=bytes.size) { "Bad image offset $off" }
                MImage.decode(bytes,off).also { decoded[index]=it }
            }
        }
    }
    fun disposeImage(index:Int) { decoded.remove(index)?.let { it.bitmap.recycle(); it.mask?.recycle() } }
    fun disposeAll() { decoded.keys.toList().forEach(::disposeImage) }
}