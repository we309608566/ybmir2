package com.mir.mobile.graphics

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.util.Log
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Optional PNG atlas fallback.
 * Manifest: <library>.atlas.json with {"image":"<png path>","frames":[
 * {"action":0,"frame":0,"x":0,"y":0,"w":32,"h":32}]}
 *
 * Manifest metadata is read on lookup; PNG decoding and frame cropping always run on
 * the provider worker, never on the GL/render thread. The first lookup schedules work
 * and returns null; the next render lookup can use the completed cached frame.
 */
class PngAtlasProvider(private val root: AssetRoot) : AssetProvider, AssetBitmapProvider {
    override val providerName: String = "PNG atlas"
    private data class Atlas(val imageFile: File, val frames: Map<Long, Rect>)
    private val atlases = ConcurrentHashMap<String, Atlas>()
    private val bitmaps = ConcurrentHashMap<String, Bitmap>()
    private val pending = ConcurrentHashMap.newKeySet<String>()
    private val lifecycleLock = Any()
    private val generation = AtomicLong(0L)
    private val closed = AtomicBoolean(false)
    private val worker = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "MirPngAtlasDecode").apply { isDaemon = true }
    }

    override fun lib(id: String): AssetLibrary? {
        if (closed.get()) return null
        val name = id.substringBeforeLast('.', id).trim()
        if (name.isBlank()) return null
        val key = name.lowercase()
        if (atlases.containsKey(key)) return AssetLibrary(name)
        val manifest = findManifest(name) ?: return null
        val atlas = runCatching {
            val json = JSONObject(manifest.readText())
            val imagePath = json.getString("image")
            val image = root.resolve(imagePath)
            require(image.isFile) { "Missing atlas image: $imagePath" }
            val framesJson = json.getJSONArray("frames")
            val frames = HashMap<Long, Rect>(framesJson.length())
            for (i in 0 until framesJson.length()) {
                val item = framesJson.getJSONObject(i)
                val action = item.optInt("action", 0)
                val frame = item.getInt("frame")
                val x = item.getInt("x")
                val y = item.getInt("y")
                val w = item.getInt("w")
                val h = item.getInt("h")
                require(frame >= 0 && x >= 0 && y >= 0 && w > 0 && h > 0)
                frames[frameKey(action, frame)] = Rect(x, y, x + w, y + h)
            }
            Atlas(image, frames)
        }.getOrElse {
            Log.w(TAG, "PNG atlas manifest failed: lib=$name reason=${it.message}")
            return null
        }
        atlases.putIfAbsent(key, atlas)
        return AssetLibrary(name)
    }

    override fun frame(lib: AssetLibrary, action: Int, frame: Int): SpriteFrame? {
        if (closed.get()) return null
        val atlas = atlases[lib.id.lowercase()] ?: return null
        val rect = atlas.frames[frameKey(action, frame)] ?: return null
        val key = "${lib.id.lowercase()}:$action:$frame"
        val cached = bitmaps[key]
        if (cached != null && !cached.isRecycled) {
            return SpriteFrame(0, 0, rect.width(), rect.height(), null, key)
        }
        if (pending.add(key)) {
            val requestGeneration = generation.get()
            try {
                worker.execute {
                try {
                    val source = BitmapFactory.decodeFile(atlas.imageFile.absolutePath)
                        ?: error("Unable to decode atlas PNG")
                    try {
                        require(rect.right <= source.width && rect.bottom <= source.height) {
                            "Atlas frame outside image bounds"
                        }
                        val crop = Bitmap.createBitmap(source, rect.left, rect.top, rect.width(), rect.height())
                        val published = synchronized(lifecycleLock) {
                            if (generation.get() != requestGeneration || atlases[lib.id.lowercase()] !== atlas) {
                                false
                            } else {
                                bitmaps.put(key, crop)?.let { previous ->
                                    if (previous !== crop && !previous.isRecycled) previous.recycle()
                                }
                                true
                            }
                        }
                        if (!published && !crop.isRecycled) crop.recycle()
                    } finally {
                        if (!source.isRecycled) source.recycle()
                    }
                } catch (failure: Throwable) {
                    Log.w(TAG, "PNG atlas frame failed: lib=${lib.id} action=$action frame=$frame reason=${failure.message}")
                } finally {
                    pending.remove(key)
                }
                }
            } catch (_: RejectedExecutionException) {
                pending.remove(key)
            }
        }
        return null
    }

    override fun bitmap(textureKey: String): Bitmap? = bitmaps[textureKey]?.takeUnless { it.isRecycled }

    override fun palette(id: String): IntArray? = null

    fun clearDecoded(recycle: Boolean = true) {
        val values = synchronized(lifecycleLock) {
            // Invalidate in-flight PNG decodes before clearing. Workers may finish,
            // but cannot publish a stale bitmap after this critical section.
            generation.incrementAndGet()
            bitmaps.values.toList().also { bitmaps.clear() }
        }
        if (recycle) values.distinct().forEach { if (!it.isRecycled) it.recycle() }
    }

    fun close() {
        if (!closed.compareAndSet(false, true)) return
        worker.shutdownNow()
        clearDecoded()
        atlases.clear()
        pending.clear()
    }

    private fun findManifest(name: String): File? {
        val relative = if (name.contains('/')) {
            listOf("$name.atlas.json")
        } else {
            listOf("Data/$name.atlas.json", "$name.atlas.json")
        }
        return relative.asSequence().mapNotNull { runCatching { root.find(it) }.getOrNull() }
            .firstOrNull()
    }

    private fun frameKey(action: Int, frame: Int): Long =
        (action.toLong() shl 32) or (frame.toLong() and 0xffff_ffffL)

    private companion object { const val TAG = "MirPngAtlas" }
}
