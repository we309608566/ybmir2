package com.mir.mobile.graphics

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap

/** .Lib v2/v3 reader aligned to Crystal Client/MirGraphics/MLibrary.cs. */
class MirLibrary(private val file:File) {
    data class ActionFrame(
        val action:Int,
        val start:Int,
        val count:Int,
        val skip:Int,
        val interval:Int,
        val effectStart:Int,
        val effectCount:Int,
        val effectSkip:Int,
        val effectInterval:Int,
        val reverse:Boolean,
        val blend:Boolean
    )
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
        version=b.int
        require(version>=2) { "Unsupported .Lib version $version" }
        val n=b.int
        require(n>=0 && n<=1_000_000) { "Invalid image count $n" }
        frameSeek=if(version>=3){require(b.remaining()>=4);b.int}else 0
        require(b.remaining().toLong()>=n.toLong()*4L) { "Truncated index table" }
        offsets=IntArray(n){b.int}
        if(version>=3 && frameSeek>0)readFrames()
        loaded=true
    }

    /** Crystal Frame(BinaryReader) = eight Int32 fields followed by two Boolean bytes. */
    private fun readFrames() {
        require(frameSeek>=0 && frameSeek.toLong()+4L<=bytes.size.toLong()) { "Invalid frame table offset" }
        val b=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        b.position(frameSeek)
        val n=b.int
        require(n in 0..100_000) { "Invalid frame count $n" }
        require(b.remaining().toLong()>=n.toLong()*35L) { "Truncated frame table" }
        repeat(n) {
            val action=b.get().toInt() and 255
            val start=b.int
            val count=b.int
            val skip=b.int
            val interval=b.int
            val effectStart=b.int
            val effectCount=b.int
            val effectSkip=b.int
            val effectInterval=b.int
            val reverse=b.get().toInt()!=0
            val blend=b.get().toInt()!=0
            frames+=ActionFrame(action,start,count,skip,interval,effectStart,effectCount,effectSkip,effectInterval,reverse,blend)
        }
    }

    fun checkImage(index:Int):DecodedImage {
        if(!loaded)initialize()
        require(index in offsets.indices) { "Image index $index out of range" }
        return decoded[index] ?: synchronized(lock) {
            decoded[index] ?: run {
                val off=offsets[index]
                require(off>=0 && off.toLong()+MImage.HEADER_SIZE<=bytes.size.toLong()) { "Bad image offset $off" }
                MImage.decode(bytes,off).also { decoded[index]=it }
            }
        }
    }
    fun disposeImage(index:Int) { decoded.remove(index)?.let { it.bitmap.recycle();it.mask?.recycle() } }
    fun disposeAll() { decoded.keys.toList().forEach(::disposeImage) }
}