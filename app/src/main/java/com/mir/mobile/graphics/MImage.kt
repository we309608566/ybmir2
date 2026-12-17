package com.mir.mobile.graphics

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.GZIPInputStream

/** 17-byte image header aligned to Crystal Client/MirGraphics/MImage.cs. */
data class ImageHeader(val width:Int,val height:Int,val x:Int,val y:Int,val shadowX:Int,val shadowY:Int,val shadow:Int,val length:Int)
data class DecodedImage(val header:ImageHeader,val bitmap:Bitmap,val maskHeader:MaskHeader?=null,val mask:Bitmap?=null)
data class MaskHeader(val width:Int,val height:Int,val x:Int,val y:Int,val length:Int)

object MImage {
    const val HEADER_SIZE=17
    fun decode(bytes:ByteArray,offset:Int):DecodedImage {
        require(offset>=0 && offset+HEADER_SIZE<=bytes.size) { "Image header outside library" }
        val b=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN); b.position(offset)
        val w=b.short.toInt() and 0xffff; val h=b.short.toInt() and 0xffff
        val x=b.short.toInt(); val y=b.short.toInt(); val sx=b.short.toInt(); val sy=b.short.toInt()
        val shadow=b.get().toInt() and 0xff; val len=b.int
        require(w>0&&h>0&&len>=0&&offset+HEADER_SIZE+len<=bytes.size) { "Invalid MImage header/data length" }
        val pixels=gzip(bytes,offset+HEADER_SIZE,len)
        val bmp=toBitmap(pixels,w,h)
        if((shadow ushr 7)==0) return DecodedImage(ImageHeader(w,h,x,y,sx,sy,shadow,len),bmp)
        val maskPos=offset+HEADER_SIZE+len
        require(maskPos+12<=bytes.size) { "Truncated mask header" }
        b.position(maskPos)
        val mw=b.short.toInt() and 0xffff; val mh=b.short.toInt() and 0xffff
        val mx=b.short.toInt(); val my=b.short.toInt(); val ml=b.int
        require(mw>0&&mh>0&&ml>=0&&maskPos+12+ml<=bytes.size) { "Invalid mask header" }
        val maskPixels=gzip(bytes,maskPos+12,ml)
        return DecodedImage(ImageHeader(w,h,x,y,sx,sy,shadow,len),bmp,MaskHeader(mw,mh,mx,my,ml),toBitmap(maskPixels,mw,mh))
    }
    private fun gzip(src:ByteArray,off:Int,len:Int):ByteArray = GZIPInputStream(ByteArrayInputStream(src,off,len)).use { it.readBytes() }
    private fun toBitmap(raw:ByteArray,w:Int,h:Int):Bitmap {
        val pixelCount=w.toLong()*h.toLong()
        require(pixelCount>0 && pixelCount<=Int.MAX_VALUE/4 && raw.size.toLong()>=pixelCount*4L) { "Decompressed pixel buffer too short or image too large" }
        val pixels=IntArray(pixelCount.toInt())
        for(i in pixels.indices) {
            val p=i*4
            val blue=raw[p].toInt() and 255; val green=raw[p+1].toInt() and 255
            val red=raw[p+2].toInt() and 255; val alpha=raw[p+3].toInt() and 255
            pixels[i]=(alpha shl 24) or (red shl 16) or (green shl 8) or blue
        }
        return Bitmap.createBitmap(pixels,w,h,Bitmap.Config.ARGB_8888)
    }
}