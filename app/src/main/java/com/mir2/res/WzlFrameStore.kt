package com.mir2.res

import android.graphics.Bitmap
import android.util.Log
import java.util.concurrent.ConcurrentHashMap

class WzlFrameStore(
    libraries: Map<String, WzlLibrary>,
    cacheBytes: Int = (Runtime.getRuntime().maxMemory() / 8L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
) {
    private val librariesByName = libraries
    private val names = libraries.keys.sortedBy { it.lowercase() }
    private val byName = names.associateBy { it.lowercase() }
    private val bitmapPool = BitmapPool((cacheBytes / 4).coerceAtLeast(1024))
    private val handles = HandleTable(cacheBytes) { bitmapPool.release(it) }
    private val fallback = FallbackChain(libraries)
    private val failedHandles = ConcurrentHashMap.newKeySet<Int>()
    private val failedRequests = ConcurrentHashMap.newKeySet<String>()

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
    fun frameByHandle(handle: Int): Bitmap? {
        val libraryIndex = (handle ushr 24) and 0xff
        val frameIndex = handle and 0x00ffffff
        val libraryName = names.getOrNull(libraryIndex) ?: return null
        return frame(libraryName, frameIndex)
    }

    @Synchronized
    fun frame(libraryName: String, frameIndex: Int): Bitmap? {
        val canonical = byName[libraryName.lowercase()]
        if (canonical == null) {
            val requestKey = "${libraryName.lowercase()}:$frameIndex"
            if (requestKey in failedRequests) return null
            val bitmap = fallback.resolve(libraryName, frameIndex) { library, index ->
                val entry = library.entries.getOrNull(index) ?: return@resolve null
                PicDecoder.decode(library.file, entry.header, bitmapPool)?.bitmap
            }
            if (bitmap == null) failedRequests.add(requestKey)
            return bitmap
        }
        val libraryIndex = names.indexOf(canonical)
        val handle = (libraryIndex shl 24) or (frameIndex and 0x00ffffff)
        handles.bitmap(handle)?.let { return it }
        if (handle in failedHandles) return null
        val bitmap = fallback.resolve(canonical, frameIndex) { library, index ->
            val entry = library.entries.getOrNull(index) ?: return@resolve null
            PicDecoder.decode(library.file, entry.header, bitmapPool)?.bitmap
        }
        if (bitmap != null) handles.putBitmap(handle, bitmap) else failedHandles.add(handle)
        return bitmap
    }

    fun frameOffset(libraryName: String, frameIndex: Int): Pair<Int, Int>? {
        val canonical = byName[libraryName.lowercase()] ?: return null
        val header = librariesByName[canonical]?.entries?.getOrNull(frameIndex)?.header ?: return null
        return header.offsetX to header.offsetY
    }

    /** Decode a bounded set of frequently visible frames on the resource IO thread. */
    fun preload(libraryName: String, frameIndices: Iterable<Int>): Int {
        var loaded = 0
        frameIndices.distinct().forEach { index ->
            if (index >= 0 && frame(libraryName, index) != null) loaded++
        }
        Log.i(TAG, "Preloaded frames library=$libraryName loaded=$loaded")
        return loaded
    }

    fun clearDecoded() = handles.clearDecoded()
    fun clear() {
        handles.clear()
        bitmapPool.clear()
        failedHandles.clear()
        failedRequests.clear()
    }

    companion object { private const val TAG = "Mir2FrameStore" }
}
