package com.mir2.android.resource

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import android.util.LruCache
import com.mir2.core.resource.WilDecodeException
import com.mir2.core.resource.WixIndexException
import com.mir2.core.resource.WilFrameDecoder
import com.mir2.core.resource.WixIndex
import java.io.File
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Read-only WIL/WIX source with /sdcard/mir2 first and APK assets as fallback.
 * Bitmap work is off the UI thread; concurrent requests for the same cache key share one decode.
 */
class WilWixBitmapRepository(
    context: Context,
    private val root: File = File("/sdcard/mir2"),
    private val executor: ExecutorService = Executors.newFixedThreadPool(2)
) : AutoCloseable {
    private val assets = context.applicationContext.assets
    private val cache = object : LruCache<String, Bitmap>(cacheBudgetKb()) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }
    private val inFlight = ConcurrentHashMap<String, CompletableFuture<Bitmap?>>()

    fun load(baseName: String, imageNumber: Int, scaleTier: String = "1x"): CompletableFuture<Bitmap?> {
        val key = "$baseName:$imageNumber:$scaleTier"
        synchronized(cache) { cache.get(key)?.let { return CompletableFuture.completedFuture(it) } }
        return inFlight.computeIfAbsent(key) {
            CompletableFuture.supplyAsync({
                try {
                    val pair = readPair(baseName) ?: return@supplyAsync null
                    val index = WixIndex.parse(pair.second, pair.first.size.toLong())
                    val slice = index.frameSlice(imageNumber)
                    if (slice == null) {
                        Log.w(TAG, "WIX_IMAGE_MISSING_OR_OUT_OF_RANGE file=$baseName image=$imageNumber")
                        return@supplyAsync null
                    }
                    if (slice.offset > Int.MAX_VALUE || slice.length > Int.MAX_VALUE) {
                        Log.e(TAG, "WIL_SLICE_TOO_LARGE file=$baseName image=$imageNumber")
                        return@supplyAsync null
                    }
                    val frame = WilFrameDecoder.decode(pair.first, slice.offset.toInt(), slice.length.toInt())
                    val bitmap = Bitmap.createBitmap(frame.argb, frame.width, frame.height, Bitmap.Config.ARGB_8888)
                    synchronized(cache) { cache.put(key, bitmap) }
                    bitmap
                } catch (error: WixIndexException) {
                    Log.e(TAG, "WIX_INDEX_ERROR code=${error.error.code} file=$baseName image=$imageNumber", error)
                    null
                } catch (error: WilDecodeException) {
                    Log.e(TAG, "WIL_DECODE_ERROR code=${error.error.code} file=$baseName image=$imageNumber", error)
                    null
                } catch (error: Exception) {
                    Log.e(TAG, "WIL_RESOURCE_LOAD_FAILED file=$baseName image=$imageNumber", error)
                    null
                }
            }, executor).whenComplete { _, _ -> inFlight.remove(key) }
        }
    }

    private fun readPair(baseName: String): Pair<ByteArray, ByteArray>? {
        val wilName = "$baseName.wil"
        val wixName = "$baseName.wix"
        return try {
            val wil = readResource(wilName) ?: run {
                Log.w(TAG, "WIL_FILE_MISSING file=$wilName")
                return null
            }
            val wix = readResource(wixName) ?: run {
                Log.w(TAG, "WIX_FILE_MISSING file=$wixName")
                return null
            }
            wil to wix
        } catch (error: Exception) {
            Log.e(TAG, "WIL_WIX_PAIR_READ_FAILED base=$baseName", error)
            null
        }
    }

    private fun readResource(name: String): ByteArray? {
        val disk = File(root, name)
        if (disk.isFile && disk.canRead()) return disk.readBytes()
        return try { assets.open("mir2/$name").use { it.readBytes() } }
        catch (_: java.io.FileNotFoundException) { null }
        catch (_: java.io.IOException) { null }
    }

    override fun close() {
        executor.shutdownNow()
        synchronized(cache) { cache.evictAll() }
        inFlight.clear()
    }

    companion object {
        private const val TAG = "Mir2WIL"
        private fun cacheBudgetKb(): Int {
            val maxMemoryKb = (Runtime.getRuntime().maxMemory() / 1024).toInt()
            return (maxMemoryKb / 8).coerceIn(4 * 1024, 64 * 1024)
        }
    }
}
