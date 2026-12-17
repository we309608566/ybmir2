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
import java.io.ByteArrayOutputStream
import java.util.zip.InflaterInputStream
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
    private data class WilArchive(val wilBytes: ByteArray, val index: WixIndex)
    private val archiveLocks = ConcurrentHashMap<String, Any>()
    private val archiveCache = object : LruCache<String, WilArchive>(archiveBudgetKb()) {
        override fun sizeOf(key: String, value: WilArchive): Int =
            ((value.wilBytes.size.toLong() + value.index.imageCount.toLong() * 8L) / 1024L)
                .coerceAtLeast(1L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }

    fun load(baseName: String, imageNumber: Int, scaleTier: String = "1x"): CompletableFuture<Bitmap?> {
        val key = "$baseName:$imageNumber:$scaleTier"
        synchronized(cache) { cache.get(key)?.let { return CompletableFuture.completedFuture(it) } }
        return inFlight.computeIfAbsent(key) {
            CompletableFuture.supplyAsync({
                try {
                    val archive = loadArchive(baseName) ?: return@supplyAsync placeholder(key)
                    if (imageNumber < 0 || imageNumber >= archive.index.imageCount) {
                        Log.e(TAG, "WIX_INDEX_OUT_OF_RANGE code=1203 file=$baseName image=$imageNumber count=${archive.index.imageCount}")
                        return@supplyAsync placeholder(key)
                    }
                    val slice = archive.index.frameSlice(imageNumber)
                    if (slice == null) {
                        Log.w(TAG, "WIX_IMAGE_MISSING code=1205 file=$baseName image=$imageNumber")
                        return@supplyAsync placeholder(key)
                    }
                    if (slice.offset > Int.MAX_VALUE || slice.length > Int.MAX_VALUE) {
                        Log.e(TAG, "WIL_SLICE_TOO_LARGE file=$baseName image=$imageNumber")
                        return@supplyAsync placeholder(key)
                    }
                    val frame = WilFrameDecoder.decode(archive.wilBytes, slice.offset.toInt(), slice.length.toInt())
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

    private fun loadArchive(baseName: String): WilArchive? {
        synchronized(archiveCache) { archiveCache.get(baseName)?.let { return it } }
        val lock = archiveLocks.computeIfAbsent(baseName) { Any() }
        synchronized(lock) {
            synchronized(archiveCache) { archiveCache.get(baseName)?.let { return it } }
            val pair = readPair(baseName) ?: return null
            val index = WixIndex.parse(pair.second, pair.first.size.toLong())
            val archive = WilArchive(pair.first, index)
            synchronized(archiveCache) { archiveCache.put(baseName, archive) }
            Log.i(TAG, "WIX_INDEX_CACHED file=$baseName entries=${index.imageCount}")
            return archive
        }
    }

    private fun readPair(baseName: String): Pair<ByteArray, ByteArray>? {
        val wilName = "$baseName.wil"
        val wixName = "$baseName.wix"
        val zlName = "$baseName.zl"
        return try {
            val diskWil = File(root, wilName)
            val diskWix = File(root, wixName)
            val diskZl = File(root, zlName)
            val diskAccess = Mir2StorageAccess.canReadFixedResourceDirectory()
            if (!diskAccess) Log.w(TAG, "MIR2_STORAGE_PERMISSION_REQUIRED path=${root.absolutePath}")
            if (diskAccess && diskWix.isFile && diskWix.canRead()) {
                if (diskWil.isFile && diskWil.canRead()) return diskWil.readBytes() to diskWix.readBytes()
                if (diskZl.isFile && diskZl.canRead()) {
                    return inflateZlib(diskZl.readBytes()) to diskWix.readBytes()
                }
            }

            // APK fallback is treated as a complete pair; never mix disk and asset members.
            val assetWix = readAsset(wixName) ?: run {
                Log.e(TAG, "WIX_FILE_MISSING code=1202 file=$wixName")
                return null
            }
            val assetWil = readAsset(wilName)
            if (assetWil != null) return assetWil to assetWix
            val assetZl = readAsset(zlName)
            if (assetZl != null) return inflateZlib(assetZl) to assetWix

            Log.e(TAG, "WIL_OR_ZL_FILE_MISSING code=1201 base=$baseName")
            null
        } catch (error: Exception) {
            Log.e(TAG, "WIL_WIX_PAIR_READ_FAILED code=1204 base=$baseName", error)
            null
        }
    }

    /** .zl is treated as one zlib-compressed WIL data file, paired with its .wix index. */
    private fun inflateZlib(compressed: ByteArray): ByteArray {
        val output = ByteArrayOutputStream()
        InflaterInputStream(compressed.inputStream()).use { input ->
            val buffer = ByteArray(8192)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                if (output.size().toLong() + count > MAX_INFLATED_BYTES) {
                    throw IllegalArgumentException("decompressed .zl exceeds safety limit")
                }
                output.write(buffer, 0, count)
            }
        }
        return output.toByteArray()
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
        private const val MAX_INFLATED_BYTES = 256L * 1024L * 1024L
        private fun archiveBudgetKb(): Int {
            val maxMemoryKb = (Runtime.getRuntime().maxMemory() / 1024).toInt()
            return (maxMemoryKb / 16).coerceIn(2 * 1024, 32 * 1024)
        }
        private fun cacheBudgetKb(): Int {
            val maxMemoryKb = (Runtime.getRuntime().maxMemory() / 1024).toInt()
            return (maxMemoryKb / 8).coerceIn(4 * 1024, 64 * 1024)
        }
    }
}
