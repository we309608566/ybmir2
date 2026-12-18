package com.mir2.res

import java.io.RandomAccessFile

/** Little-endian primitives shared by the MAP reader. WIL/WIX parsing lives in Wil. */
object Wix {
    internal fun readU16LE(raf: RandomAccessFile): Int {
        val lo = raf.read()
        val hi = raf.read()
        require(lo >= 0 && hi >= 0) { "Unexpected EOF reading uint16" }
        return lo or (hi shl 8)
    }
}
