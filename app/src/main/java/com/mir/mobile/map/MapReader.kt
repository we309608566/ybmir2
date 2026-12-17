package com.mir.mobile.map

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Crystal-compatible classic Mir2 map decoder.
 * Detection and tile offsets align to Crystal Client/MirObjects/MapCode.cs MapReader.
 */
object MapReader {
    data class MapData(val width:Int,val height:Int,val cells:Array<Array<CellInfo>>,val format:Int)
    private const val HEADER_SIZE=52

    fun read(file:File):MapData=read(file.readBytes())

    fun read(bytes:ByteArray):MapData {
        require(bytes.size>=HEADER_SIZE) { "Truncated .map file" }
        val b=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val width=b.getShort(0).toInt()
        val height=b.getShort(2).toInt()
        require(width in 1..4096&&height in 1..4096) { "Invalid map dimensions $width x $height" }
        val count=width.toLong()*height.toLong()
        require(count<=1_000_000) { "Map too large" }

        // Crystal map-format signature dispatch. Type 100 and anti-hack variants are rejected explicitly.
        if((bytes[2].toInt() and 255)==0x43&&(bytes[3].toInt() and 255)==0x23)
            throw UnsupportedOperationException("Crystal custom map type 100 is not implemented yet")
        if(bytes[0].toInt()==0)
            throw UnsupportedOperationException("Wemade Mir3 map type 5 is not implemented yet")
        if((bytes[0].toInt() and 255)==0x0f&&(bytes[5].toInt() and 255)==0x53&&(bytes[14].toInt() and 255)==0x33)
            throw UnsupportedOperationException("Shanda Mir3 map type 6 is not implemented yet")
        if((bytes[0].toInt() and 255)==0x15&&(bytes[4].toInt() and 255)==0x32&&(bytes[6].toInt() and 255)==0x41&&(bytes[19].toInt() and 255)==0x31)
            throw UnsupportedOperationException("Wemade anti-hack map type 4 is not supported")
        if((bytes[0].toInt() and 255)==0x10&&(bytes[2].toInt() and 255)==0x61&&(bytes[7].toInt() and 255)==0x31&&(bytes[14].toInt() and 255)==0x31)
            return readType1(bytes)
        val width=b.getShort(0).toInt()
        val height=b.getShort(2).toInt()
        require(width in 1..4096&&height in 1..4096) { "Invalid map dimensions $width x $height" }
        val count=width.toLong()*height.toLong()
        if(((bytes[4].toInt() and 255)==0x0f || (bytes[4].toInt() and 255)==0x03) &&
            (bytes[18].toInt() and 255)==0x0d&&(bytes[19].toInt() and 255)==0x0a) {
            val recordBytes=if(bytes.size>HEADER_SIZE+count*14L) 40 else 14
            return if(recordBytes==40) readType3(bytes,width,height) else readType2(bytes,width,height)
        }
        return readType0(bytes,width,height)
    }

    private fun readType0(bytes:ByteArray,w:Int,h:Int):MapData {
        require(bytes.size>=HEADER_SIZE+w.toLong()*h*12L) { "Truncated classic Mir2 map cells" }
        val b=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);b.position(HEADER_SIZE)
        val cells=Array(h){Array(w){CellInfo()} }
        for(x in 0 until w)for(y in 0 until h) {
            val back=unsignedShort(b);val middle=unsignedShort(b);val front=unsignedShort(b)
            val door=b.get().toInt() and 0x7f;val doorOffset=b.get().toInt() and 255
            val frontFrame=b.get().toInt() and 255;val frontTick=b.get().toInt() and 255
            val frontIndex=(b.get().toInt() and 255)+2;val light=b.get().toInt() and 255
            cells[y][x]=CellInfo(
                backImage=normalizeBack(back),middleImage=middle,frontImage=front,
                doorIndex=door,doorOffset=doorOffset,frontAnimationFrame=frontFrame,
                frontAnimationTick=frontTick,frontIndex=frontIndex,backIndex=0,middleIndex=1,light=light
            )
        }
        return MapData(w,h,cells,0)
    }

    private fun readType2(bytes:ByteArray,w:Int,h:Int):MapData {
        require(bytes.size>=HEADER_SIZE+w.toLong()*h*14L) { "Truncated Shanda Mir2 map cells" }
        val b=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);b.position(HEADER_SIZE)
        val cells=Array(h){Array(w){CellInfo()} }
        for(x in 0 until w)for(y in 0 until h) {
            val back=unsignedShort(b);val middle=unsignedShort(b);val front=unsignedShort(b)
            val door=b.get().toInt() and 0x7f;val doorOffset=b.get().toInt() and 255
            val frontFrame=b.get().toInt() and 255;val frontTick=b.get().toInt() and 255
            val frontIndex=(b.get().toInt() and 255)+120;val light=b.get().toInt() and 255
            val backIndex=(b.get().toInt() and 255)+100;val middleIndex=(b.get().toInt() and 255)+110
            cells[y][x]=CellInfo(backImage=normalizeBack(back),middleImage=middle,frontImage=front,
                doorIndex=door,doorOffset=doorOffset,frontAnimationFrame=frontFrame,frontAnimationTick=frontTick,
                frontIndex=frontIndex,backIndex=backIndex,middleIndex=middleIndex,light=light)
        }
        return MapData(w,h,cells,2)
    }

    private fun readType3(bytes:ByteArray,w:Int,h:Int):MapData {
        val recordSize=40
        require(bytes.size>=HEADER_SIZE+w.toLong()*h*recordSize) { "Truncated extended Shanda Mir2 map cells" }
        val b=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);b.position(HEADER_SIZE)
        val cells=Array(h){Array(w){CellInfo()} }
        for(x in 0 until w)for(y in 0 until h) {
            val back=unsignedShort(b);val middle=unsignedShort(b);val front=unsignedShort(b)
            val door=b.get().toInt() and 0x7f;val doorOffset=b.get().toInt() and 255
            val frontFrame=b.get().toInt() and 255;val frontTick=b.get().toInt() and 255
            val frontIndex=(b.get().toInt() and 255)+120;val light=b.get().toInt() and 255
            val backIndex=(b.get().toInt() and 255)+100;val middleIndex=(b.get().toInt() and 255)+110
            val tileImage=unsignedShort(b)
            b.position(b.position()+7)
            val tileFrames=b.get().toInt() and 255
            val tileOffset=b.short.toInt()
            b.position(b.position()+14)
            cells[y][x]=CellInfo(backImage=normalizeBack(back),middleImage=middle,frontImage=front,
                doorIndex=door,doorOffset=doorOffset,frontAnimationFrame=frontFrame,frontAnimationTick=frontTick,
                frontIndex=frontIndex,backIndex=backIndex,middleIndex=middleIndex,tileAnimationImage=tileImage,
                tileAnimationFrames=tileFrames,tileAnimationOffset=tileOffset,light=light)
        }
        return MapData(w,h,cells,3)
    }

    private fun readType1(bytes:ByteArray):MapData {
        require(bytes.size>=54)
        val b=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val offset=21
        val encodedW=b.getShort(offset).toInt();val xor=b.getShort(offset+2).toInt();val encodedH=b.getShort(offset+4).toInt()
        val w=encodedW xor xor;val h=encodedH xor xor
        require(w in 1..4096&&h in 1..4096&&bytes.size>=54+w.toLong()*h*16L) { "Invalid or truncated 2010 map" }
        b.position(54)
        val cells=Array(h){Array(w){CellInfo()} }
        for(x in 0 until w)for(y in 0 until h) {
            val back=(b.int xor 0xAA38AA38)
            val middle=(b.short.toInt() xor xor) and 0xffff
            val front=(b.short.toInt() xor xor) and 0xffff
            val door=b.get().toInt() and 0x7f;val doorOffset=b.get().toInt() and 255
            val frontFrame=b.get().toInt() and 255;val frontTick=b.get().toInt() and 255
            var frontIndex=(b.get().toInt() and 255)+2
            val light=b.get().toInt() and 255;val unknown=b.get().toInt() and 255;b.get()
            if(frontIndex==102)frontIndex=90
            if(frontIndex>=255)frontIndex=-1
            cells[y][x]=CellInfo(backImage=normalizeBack(back),middleImage=middle,frontImage=front,
                doorIndex=door,doorOffset=doorOffset,frontAnimationFrame=frontFrame,frontAnimationTick=frontTick,
                frontIndex=frontIndex,backIndex=0,middleIndex=1,light=light,unknown=unknown)
        }
        return MapData(w,h,cells,1)
    }

    private fun unsignedShort(b:ByteBuffer)=b.short.toInt() and 0xffff
    private fun normalizeBack(value:Int):Int=if((value and 0x8000)!=0)((value and 0x7fff) or 0x20000000) else value
}