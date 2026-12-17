package com.mir2.res

import android.graphics.Bitmap
import android.util.LruCache
import java.io.File

data class FrameMeta(
    val library: File,
    val entry: WzlEntry,
    val width: Int? = null,
    val height: Int? = null,
    val pixelOffset: Long? = null
)

class HandleTable(maxBytes: Int, private val onEvicted: (Bitmap) -> Unit = { bitmap -> if (!bitmap.isRecycled) bitmap.recycle() }) {
    private val metadata = HashMap<Int, FrameMeta>()
    private val decoded = object : LruCache<Int, Bitmap>(maxBytes.coerceAtLeast(1024)) {
        override fun sizeOf(key: Int, value: Bitmap): Int = value.allocationByteCount
        override fun entryRemoved(evicted: Boolean, key: Int, oldValue: Bitmap, newValue: Bitmap?) {
            if (evicted && oldValue !== newValue && !oldValue.isRecycled) onEvicted(oldValue)
        }
    }

    fun register(libraryIndex: Int, entry: WzlEntry) {
        require(libraryIndex in 0..255) { "Library index must fit handle high byte: $libraryIndex" }
        val handle = (libraryIndex shl 24) or (entry.index and 0x00ffffff)
        metadata[handle] = FrameMeta(File(""), entry)
    }

    fun register(handle: Int, meta: FrameMeta) { metadata[handle] = meta }
    fun metadata(handle: Int): FrameMeta? = metadata[handle]
    fun bitmap(handle: Int): Bitmap? = decoded.get(handle)
    fun putBitmap(handle: Int, bitmap: Bitmap) { decoded.put(handle, bitmap) }
    fun clearDecoded() { decoded.evictAll() }
    fun clear() { decoded.evictAll(); metadata.clear() }
    val metadataCount: Int get() = metadata.size
}
