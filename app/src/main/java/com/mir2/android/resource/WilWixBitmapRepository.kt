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
                    val pair = readPair(baseName) ?: return@supplyAsync placeholder(key)
                    val index = WixIndex.parse(pair.second, pair.first.size.toLong())
                    val slice = index.frameSlice(imageNumber)
                    if (slice == null) {
                        Log.w(TAG, "WIX_IMAGE_MISSING_OR_OUT_OF_RANGE file=$baseName image=$imageNumber")
                        return@supplyAsync placeholder(key)
                    }
                    if (slice.offset > Int.MAX_VALUE || slice.length > Int.MAX_VALUE) {
                        Log.e(TAG, "WIL_SLICE_TOO_LARGE file=$baseName image=$imageNumber")
                        return@supplyAsync placeholder(key)
                    }
                    val frame = WilFrameDecoder.decode(pair.first, slice.offset.toInt(), slice.length.toInt())
                    val bitmap = Bitmap.createBitmap(frame.argb, frame.width, frame.height, Bitmap.Config.ARGB_8888)
                    synchronized(cache) { cache.put(key, bitmap) }
                    bitmap
                } catch (error: WixIndexException) {
                    Log.e(TAG, "WIX_INDEX_ERROR code=\${error.error.code} file=$baseName image=$imageNumber", error)
                    placeholder(key)
                } catch (error: WilDecodeException) {
                    Log.e(TAG, "WIL_DECODE_ERROR code=\${error.error.code} file=$baseName image=$imageNumber", error)
                    placeholder(key)
                } catch (error: Exception) {
                    Log.e(TAG, "WIL_RESOURCE_LOAD_FAILED file=$baseName image=$imageNumber", error)
                    placeholder(key)
                }
            }, executor).whenComplete { _, _ -> inFlight.remove(key) }
        }
    }

    private fun readPair(baseName: String): Pair<ByteArray, ByteArray>? {
        val wilName = "$baseName.wil"
        val wixName = "$baseName.wix"
        return try {
            val diskWil = File(root, wilName)
            val diskWix = File(root, wixName)
            if (diskWil.isFile && diskWil.canRead() && diskWix.isFile && diskWix.canRead()) {
                return diskWil.readBytes() to diskWix.readBytes()
            }
            // Never mix one disk member with one APK asset member.
            val assetWil = readAsset(wilName)
            val assetWix = readAsset(wixName)
            if (assetWil != null && assetWix != null) return assetWil to assetWix
            if (!diskWil.isFile && assetWil == null) Log.w(TAG, "WIL_FILE_MISSING file=$wilName")
            if (!diskWix.isFile && assetWix == null) Log.w(TAG, "WIX_FILE_MISSING file=$wixName")
            null
        } catch (error: Exception) {
            Log.e(TAG, "WIL_WIX_PAIR_READ_FAILED base=$baseName", error)
            null
        }
    }

    private fun readAsset(name: String): ByteArray? = try {
        assets.open("mir2/$name").use { it.readBytes() }
    } catch (_: java.io.FileNotFoundException) { null }
      catch (_: java.io.IOException) { null }

    private fun placeholder(key: String): Bitmap {
        synchronized(cache) { cache.get(key)?.let { return it } }
        val bitmap = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        val paint = android.graphics.Paint()
        for (y in 0 until 4) for (x in 0 until 4) {
            paint.color = if ((x + y) % 2 == 0) 0xff555555.toInt() else 0xff999999.toInt()
            canvas.drawRect(x * 8f, y * 8f, (x + 1) * 8f, (y + 1) * 8f, paint)
        }
        paint.color = 0xffff00ff.toInt()
        paint.strokeWidth = 2f
        canvas.drawLine(2f, 2f, 30f, 30f, paint)
        canvas.drawLine(30f, 2f, 2f, 30f, paint)
        synchronized(cache) { cache.put(key, bitmap) }
        Log.w(TAG, "WIL_PLACEHOLDER_USED key=$key")
        return bitmap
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
