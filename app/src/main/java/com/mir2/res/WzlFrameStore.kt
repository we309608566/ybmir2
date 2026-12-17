package com.mir2.res

import android.graphics.Bitmap
import android.util.Log

class WzlFrameStore(
    libraries: List<WzlLibrary>,
    cacheBytes: Int = (Runtime.getRuntime().maxMemory() / 8L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
) {
    private val byIndex = libraries.take(256)
    private val handles = HandleTable(cacheBytes)

    init {
        byIndex.forEachIndexed { libraryIndex, library ->
            library.entries.forEach { entry ->
                val handle = (libraryIndex shl 24) or (entry.index and 0x00ffffff)
                handles.register(handle, FrameMeta(library.file, entry))
            }
            Log.i(TAG, "Indexed library index=$libraryIndex name=${library.file.name} frames=${library.entries.size}")
        }
    }

    /** Metadata is indexed eagerly; bitmap pixels are decoded only on first request. */
    @Synchronized
    fun frame(handle: Int): Bitmap? {
        handles.bitmap(handle)?.let { return it }
        val meta = handles.metadata(handle)
        if (meta == null) {
            Log.e(TAG, "Unknown frame handle=0x${handle.toUInt().toString(16)}")
            return null
        }
        val bitmap = PicDecoder.decode(meta.library, meta.entry.dataOffset.toLong())?.bitmap
        if (bitmap == null) {
            Log.e(TAG, "Frame decode failed file=${meta.library.name} index=${meta.entry.index}")
            return null
        }
        handles.putBitmap(handle, bitmap)
        return bitmap
    }

    fun clearDecoded() = handles.clearDecoded()
    fun clear() = handles.clear()

    companion object { private const val TAG = "Mir2FrameStore" }
}
