package com.mir2.res

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.util.ArrayDeque

class BitmapPool(private val maxBytes: Int) {
    private val pool = ArrayDeque<Bitmap>()
    private var pooledBytes = 0

    @Synchronized
    fun acquire(width: Int, height: Int, config: Bitmap.Config = Bitmap.Config.ARGB_8888): Bitmap {
        val iterator = pool.iterator()
        while (iterator.hasNext()) {
            val candidate = iterator.next()
            if (!candidate.isRecycled && candidate.width == width && candidate.height == height && candidate.config == config) {
                iterator.remove()
                pooledBytes -= candidate.allocationByteCount
                candidate.eraseColor(android.graphics.Color.TRANSPARENT)
                return candidate
            }
        }
        return Bitmap.createBitmap(width, height, config)
    }

    @Synchronized
    fun release(bitmap: Bitmap) {
        if (bitmap.isRecycled || bitmap.isMutable.not()) return
        val bytes = bitmap.allocationByteCount
        if (bytes > maxBytes || pooledBytes + bytes > maxBytes) {
            bitmap.recycle()
            return
        }
        pool.addLast(bitmap)
        pooledBytes += bytes
    }

    @Synchronized
    fun clear() {
        while (pool.isNotEmpty()) pool.removeFirst().recycle()
        pooledBytes = 0
    }
}
