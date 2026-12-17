package com.mir.mobile.map

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Binary .map reader. Header/layout must be validated against the target client build before enabling real maps. */
object MapReader {
    data class MapData(val width:Int,val height:Int,val cells:Array<Array<CellInfo>>)
    fun read(file:File):MapData {
        val bytes=file.readBytes()
        require(bytes.size>=4){"Truncated map file"}
        val b=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val width=b.short.toInt() and 0xffff
        val height=b.short.toInt() and 0xffff
        require(width in 1..4096&&height in 1..4096){"Invalid map dimensions"}
        val count=width.toLong()*height
        require(count<=1_000_000){"Map too large"}
        // Cell decoding is deliberately gated: Crystal map variants have versioned cell records.
        // Reject unknown payload instead of silently rendering corrupt map data.
        throw UnsupportedOperationException("Map cell record layout not yet implemented for this .map variant (${width}x${height}).")
    }
}