package com.mir2.res

import android.graphics.Bitmap
import android.util.Log
import android.util.LruCache
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CancellationException
import java.util.concurrent.ExecutionException
import java.util.concurrent.FutureTask
import java.util.concurrent.atomic.AtomicBoolean

/** Exact-library WIL/WIX frame access with a bounded decoded bitmap cache. */
class WilFrameStore(
    libraries: Map<String, WilLibrary>,
    cacheBytes: Int = (Runtime.getRuntime().maxMemory() / 8L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
) {
    private val names = libraries.keys.sortedBy { it.lowercase() }
    private val byName = libraries.entries.associate { it.key.lowercase() to it.value }
    private val reportedMissing = ConcurrentHashMap.newKeySet<String>()
    // Share an in-flight decode between the render thread and background preloader.
    private val inFlightDecodes = ConcurrentHashMap<String, FutureTask<Bitmap?>>()
    // Frame anchors are immutable WIL header data; cache them to avoid opening the WIL
    // file again on every render for the player and each visible foreground object.
    private val frameMetaCache = ConcurrentHashMap<String, WilFrameMeta>()
    private val closed = AtomicBoolean(false)
    private val lifecycleLock = Any()
    private val cache = object : LruCache<String, Bitmap>((cacheBytes / 1024).coerceAtLeast(1)) {
        override fun sizeOf(key: String, value: Bitmap): Int = ((value.allocationByteCount + 1023) / 1024).coerceAtLeast(1)
        // Do not recycle on eviction: the render thread may still hold a bitmap
        // reference after the cache lock is released. Once no caller references it,
        // normal GC can reclaim the bitmap safely.
    }

    fun frameByHandle(handle: Int): Bitmap? {
        if (closed.get()) return null
        val libraryIndex = (handle ushr 24) and 0xff
        val frameIndex = handle and 0x00ffffff
        val libraryName = names.getOrNull(libraryIndex) ?: return null
        return frame(libraryName, frameIndex)
    }

    fun frame(libraryName: String, frameIndex: Int): Bitmap? {
        if (closed.get()) return null
        if (frameIndex < 0) {
            reportMissing(libraryName, frameIndex, "negative frame index")
            return null
        }
        val library = byName[libraryName.lowercase()] ?: run {
            reportMissing(libraryName, frameIndex, "WIL library not opened")
            return null
        }
        if (frameIndex !in library.offsets.indices) {
            reportMissing(libraryName, frameIndex, "frame index outside WIX table (count=${library.offsets.size})")
            return null
        }
        if (library.offsets[frameIndex] == 0) {
            reportMissing(libraryName, frameIndex, "WIX entry has no frame offset")
            return null
        }
        val key = "${library.file.absolutePath.lowercase()}:$frameIndex"
        cache.get(key)?.let { return it }

        val created = FutureTask<Bitmap?> { Wil.decode(library, frameIndex) }
        val existing = synchronized(lifecycleLock) {
            if (closed.get()) return null
            inFlightDecodes.putIfAbsent(key, created)
        }
        val task = existing ?: created
        if (existing == null) task.run()
        try {
            val bitmap = task.get() ?: run {
                reportMissing(libraryName, frameIndex, "frame decode returned no bitmap")
                return null
            }
            synchronized(lifecycleLock) {
                if (closed.get()) return null
                cache.put(key, bitmap)
            }
            return bitmap
        } catch (_: CancellationException) {
            return null
        } catch (t: InterruptedException) {
            Thread.currentThread().interrupt()
            return null
        } catch (t: ExecutionException) {
            val cause = t.cause
            if (cause is Error) throw cause
            reportMissing(libraryName, frameIndex, "frame decode failed: ${cause?.message ?: t.message}")
            return null
        } finally {
            if (existing == null) inFlightDecodes.remove(key, task)
        }
    }

    /** Use at required UI/map checkpoints where a missing frame must fail loudly. */
    fun frameRequired(libraryName: String, frameIndex: Int): Bitmap =
        frame(libraryName, frameIndex)
            ?: throw IllegalStateException("Required WIL frame missing: library=$libraryName frame=$frameIndex")

    private fun reportMissing(libraryName: String, frameIndex: Int, reason: String) {
        val key = "${libraryName.lowercase()}:$frameIndex"
        if (reportedMissing.add(key)) {
            Log.e(TAG, "Missing WIL frame library=$libraryName frame=$frameIndex reason=$reason")
        }
    }

    fun frameOffset(libraryName: String, frameIndex: Int): Pair<Int, Int>? {
        if (closed.get()) return null
        val library = byName[libraryName.lowercase()] ?: run {
            reportMissing(libraryName, frameIndex, "WIL library not opened for frame metadata")
            return null
        }
        if (frameIndex !in library.offsets.indices || library.offsets[frameIndex] == 0) {
            reportMissing(libraryName, frameIndex, "frame metadata unavailable in WIX table")
            return null
        }
        val key = "${library.file.absolutePath.lowercase()}:$frameIndex"
        // Never perform file I/O while holding lifecycleLock: close() must be
        // able to cancel outstanding work and release caches without waiting for
        // a slow storage read. Metadata is immutable, so concurrent misses may
        // safely decode the same small header and race to publish one value.
        frameMetaCache[key]?.let { return it.hotX to it.hotY }
        if (closed.get()) return null
        val decoded = Wil.frameMeta(library, frameIndex) ?: run {
            if (!closed.get()) reportMissing(libraryName, frameIndex, "frame metadata decode failed")
            return null
        }
        synchronized(lifecycleLock) {
            if (closed.get()) return null
            frameMetaCache.putIfAbsent(key, decoded)
        }
        val meta = frameMetaCache[key] ?: return null
        return meta.hotX to meta.hotY
    }

    /**
     * Decode a batch of frames while allowing the caller to stop stale background work.
     * The predicate is checked between frames, not while a single frame is being decoded.
     */
    fun preload(
        libraryName: String,
        frameIndices: Iterable<Int>,
        shouldContinue: () -> Boolean = { true }
    ): Int {
        var loaded = 0
        for (index in frameIndices.distinct()) {
            if (closed.get() || !shouldContinue()) break
            if (frame(libraryName, index) != null) {
                loaded++
                // Rendering asks for the WIL hotspot immediately after obtaining
                // a bitmap. Warm that small header read here as well, so the first
                // visible draw does not open the same WIL file on the render thread.
                if (closed.get() || !shouldContinue()) break
                frameOffset(libraryName, index)
            }
        }
        Log.i(TAG, "Preloaded WIL frames library=$libraryName loaded=$loaded")
        return loaded
    }

    fun clearDecoded() = cache.evictAll()
    fun clear() = cache.evictAll()

    /** Release cached references when the owning Activity replaces or destroys this store. */
    fun close() {
        synchronized(lifecycleLock) {
            if (!closed.compareAndSet(false, true)) return
            inFlightDecodes.values.forEach { it.cancel(true) }
            inFlightDecodes.clear()
            cache.evictAll()
            frameMetaCache.clear()
            reportedMissing.clear()
        }
    }

    companion object { private const val TAG = "Mir2WilFrameStore" }
}
