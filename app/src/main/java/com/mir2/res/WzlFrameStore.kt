package com.mir2.res

import android.graphics.Bitmap
import android.util.Log

class WzlFrameStore(
    libraries: Map<String, WzlLibrary>,
    cacheBytes: Int = (Runtime.getRuntime().maxMemory() / 8L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
) {
    private val names = libraries.keys.sortedBy { it.lowercase() }
    private val byName = names.associateBy { it.lowercase() }
    private val handles = HandleTable(cacheBytes)

    init {
        names.forEachIndexed { libraryIndex, name ->
            val library = libraries.getValue(name)
            require(libraryIndex <= 255) { "Too many WZL libraries: ${names.size}" }
            library.entries.forEach { entry ->
                val handle = (libraryIndex shl 24) or (entry.index and 0x00ffffff)
                handles.register(handle, FrameMeta(library.file, entry))
            }
            Log.i(TAG, "Indexed library index=$libraryIndex name=${library.file.name} frames=${library.entries.size}")
        }
    }

    @Synchronized
    fun frame(libraryName: String, frameIndex: Int): Bitmap? {
        val canonical = byName[libraryName.lowercase()] ?: run {
            Log.e(TAG, "Unknown WZL library=$libraryName")
            return null
        }
        val libraryIndex = names.indexOf(canonical)
        val handle = (libraryIndex shl 24) or (frameIndex and 0x00ffffff)
        handles.bitmap(handle)?.let { return it }
        val meta = handles.metadata(handle)
        if (meta == null) {
            Log.e(TAG, "Unknown frame library=$libraryName index=$frameIndex")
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
