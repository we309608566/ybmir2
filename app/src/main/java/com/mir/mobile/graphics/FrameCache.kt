package com.mir.mobile.graphics

import android.graphics.Bitmap
import java.util.LinkedHashMap

/** CPU decoded-frame LRU. Bitmap disposal policy is completed in the lifecycle step. */
class FrameCache(private val maxBytes: Long = DEFAULT_MAX_BYTES) {
    private data class Entry(val bitmap: Bitmap, val bytes: Long)
    private val entries = LinkedHashMap<AssetKey, Entry>(16, 0.75f, true)
    private var usedBytes = 0L

    init { require(maxBytes > 0L) }

    @Synchronized fun get(key: AssetKey): Bitmap? = entries[key]?.bitmap

    @Synchronized fun put(key: AssetKey, bitmap: Bitmap) {
        val bytes = bitmap.allocationByteCount.toLong()
        require(bytes >= 0L)
        entries.remove(key)?.let { usedBytes -= it.bytes }
        if (bytes > maxBytes) return
        entries[key] = Entry(bitmap, bytes)
        usedBytes += bytes
        trim()
    }

    @Synchronized fun remove(key: AssetKey): Bitmap? {
        val entry = entries.remove(key) ?: return null
        usedBytes -= entry.bytes
        return entry.bitmap
    }

    @Synchronized fun clear() {
        entries.clear()
        usedBytes = 0L
    }

    @Synchronized fun size(): Int = entries.size
    @Synchronized fun byteSize(): Long = usedBytes

    private fun trim() {
        val iterator = entries.entries.iterator()
        while (usedBytes > maxBytes && iterator.hasNext()) {
            usedBytes -= iterator.next().value.bytes
            iterator.remove()
        }
    }

    companion object { const val DEFAULT_MAX_BYTES = 96L * 1024L * 1024L }
}
