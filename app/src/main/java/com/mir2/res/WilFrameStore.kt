package com.mir2.res

import android.graphics.Bitmap
import android.util.Log
import android.util.LruCache

/** Exact-library WIL/WIX frame access with a bounded decoded bitmap cache. */
class WilFrameStore(
    libraries: Map<String, WilLibrary>,
    cacheBytes: Int = (Runtime.getRuntime().maxMemory() / 8L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
) {
    private val names = libraries.keys.sortedBy { it.lowercase() }
    private val byName = libraries.entries.associate { it.key.lowercase() to it.value }
    private val cache = object : LruCache<String, Bitmap>((cacheBytes / 1024).coerceAtLeast(1)) {
        override fun sizeOf(key: String, value: Bitmap): Int = ((value.allocationByteCount + 1023) / 1024).coerceAtLeast(1)
        override fun entryRemoved(evicted: Boolean, key: String, oldValue: Bitmap, newValue: Bitmap?) {
            if (evicted && oldValue !== newValue && !oldValue.isRecycled) oldValue.recycle()
        }
    }

    fun frameByHandle(handle: Int): Bitmap? {
        val libraryIndex = (handle ushr 24) and 0xff
        val frameIndex = handle and 0x00ffffff
        val libraryName = names.getOrNull(libraryIndex) ?: return null
        return frame(libraryName, frameIndex)
    }

    fun frame(libraryName: String, frameIndex: Int): Bitmap? {
        if (frameIndex < 0) return null
        val library = byName[libraryName.lowercase()] ?: return null
        if (frameIndex !in library.offsets.indices) return null
        val key = "${library.file.absolutePath.lowercase()}:$frameIndex"
        cache.get(key)?.let { return it }
        val bitmap = Wil.decode(library, frameIndex) ?: return null
        cache.put(key, bitmap)
        return bitmap
    }

    fun frameOffset(libraryName: String, frameIndex: Int): Pair<Int, Int>? {
        val library = byName[libraryName.lowercase()] ?: return null
        val meta = Wil.frameMeta(library, frameIndex) ?: return null
        return meta.hotX to meta.hotY
    }

    fun preload(libraryName: String, frameIndices: Iterable<Int>): Int {
        var loaded = 0
        frameIndices.distinct().forEach { if (frame(libraryName, it) != null) loaded++ }
        Log.i(TAG, "Preloaded WIL frames library=$libraryName loaded=$loaded")
        return loaded
    }

    fun clearDecoded() = cache.evictAll()
    fun clear() = cache.evictAll()

    companion object { private const val TAG = "Mir2WilFrameStore" }
}
