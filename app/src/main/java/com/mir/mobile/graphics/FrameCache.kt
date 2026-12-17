package com.mir.mobile.graphics

import android.graphics.Bitmap
import android.content.ComponentCallbacks2
import java.util.LinkedHashMap

/**
 * CPU decoded-frame LRU. Provider-owned bitmaps are non-owning by default;
 * callers may opt in to cache ownership when they create an independent bitmap.
 */
class FrameCache(private val maxBytes: Long = DEFAULT_MAX_BYTES) {
    private data class Entry(val bitmap: Bitmap, val bytes: Long, val owned: Boolean)
    private val entries = LinkedHashMap<AssetKey, Entry>(16, 0.75f, true)
    private var usedBytes = 0L

    init { require(maxBytes > 0L) }

    @Synchronized fun get(key: AssetKey): Bitmap? =
        entries[key]?.bitmap?.takeUnless { it.isRecycled }

    @Synchronized fun put(key: AssetKey, bitmap: Bitmap, takeOwnership: Boolean = false) {
        if (bitmap.isRecycled) return
        val bytes = bitmap.allocationByteCount.toLong().coerceAtLeast(0L)
        val previous = entries.remove(key)
        if (previous != null) {
            usedBytes -= previous.bytes
            if (previous.owned && previous.bitmap !== bitmap) recycle(previous.bitmap)
        }
        if (bytes > maxBytes) return
        entries[key] = Entry(bitmap, bytes, takeOwnership)
        usedBytes += bytes
        trimTo(maxBytes)
    }

    @Synchronized fun remove(key: AssetKey, recycleOwned: Boolean = false): Bitmap? {
        val entry = entries.remove(key) ?: return null
        usedBytes -= entry.bytes
        if (recycleOwned && entry.owned) recycle(entry.bitmap)
        return entry.bitmap
    }

    @Synchronized fun clear(recycleOwned: Boolean = false) {
        if (recycleOwned) entries.values.filter { it.owned }.forEach { recycle(it.bitmap) }
        entries.clear()
        usedBytes = 0L
    }

    /** Android ComponentCallbacks2 trim levels; safe to call from lifecycle callbacks. */
    @Synchronized fun onTrimMemory(level: Int) {
        when {
            level >= ComponentCallbacks2.TRIM_MEMORY_COMPLETE -> clear(recycleOwned = true)
            level >= ComponentCallbacks2.TRIM_MEMORY_MODERATE -> trimTo(maxBytes / 4L)
            level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND -> trimTo(maxBytes / 2L)
            level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> trimTo(maxBytes * 3L / 4L)
        }
    }

    /** Pause/resume may invalidate transient CPU copies while retaining provider indexes. */
    @Synchronized fun onPause(recycleOwned: Boolean = true) = clear(recycleOwned)

    @Synchronized fun size(): Int = entries.size
    @Synchronized fun byteSize(): Long = usedBytes

    private fun trimTo(targetBytes: Long) {
        val iterator = entries.entries.iterator()
        while (usedBytes > targetBytes && iterator.hasNext()) {
            val entry = iterator.next().value
            usedBytes -= entry.bytes
            iterator.remove()
            if (entry.owned) recycle(entry.bitmap)
        }
    }

    private fun recycle(bitmap: Bitmap) {
        if (!bitmap.isRecycled) bitmap.recycle()
    }

    companion object { const val DEFAULT_MAX_BYTES = 96L * 1024L * 1024L }
}
