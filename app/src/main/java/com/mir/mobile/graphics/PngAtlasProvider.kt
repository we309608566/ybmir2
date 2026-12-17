package com.mir.mobile.graphics

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Optional PNG atlas fallback.
 *
 * Manifest: <library>.atlas.json with {"image":"<png path>","frames":[
 * {"action":0,"frame":0,"x":0,"y":0,"w":32,"h":32}]}
 * Paths are resolved beneath filesDir/mir2 by AssetRoot.
 */
class PngAtlasProvider(private val root: AssetRoot) : AssetProvider {
    override val providerName: String = "PNG atlas"
    private data class Atlas(val imageFile: File, val frames: Map<Long, Rect>)
    private val atlases = ConcurrentHashMap<String, Atlas>()
    private val bitmaps = ConcurrentHashMap<String, Bitmap>()

    override fun lib(id: String): AssetLibrary? {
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
        }.getOrNull() ?: return null
        atlases[key] = atlas
        return AssetLibrary(name)
    }

    override fun frame(lib: AssetLibrary, action: Int, frame: Int): SpriteFrame? {
        val atlas = atlases[lib.id.lowercase()] ?: return null
        val rect = atlas.frames[frameKey(action, frame)] ?: return null
        val key = "${lib.id.lowercase()}:$action:$frame"
        if (!bitmaps.containsKey(key)) {
            val source = BitmapFactory.decodeFile(atlas.imageFile.absolutePath) ?: return null
            val crop = try {
                require(rect.right <= source.width && rect.bottom <= source.height) {
                    "Atlas frame outside image bounds"
                }
                Bitmap.createBitmap(source, rect.left, rect.top, rect.width(), rect.height())
            } catch (_: Throwable) {
                null
            } finally {
                source.recycle()
            } ?: return null
            bitmaps[key] = crop
        }
        return SpriteFrame(0, 0, rect.width(), rect.height(), null, key)
    }

    fun bitmap(textureKey: String): Bitmap? = bitmaps[textureKey]

    override fun palette(id: String): IntArray? = null

    fun clearDecoded(recycle: Boolean = true) {
        val values = bitmaps.values.toList()
        bitmaps.clear()
        if (recycle) values.distinct().forEach { if (!it.isRecycled) it.recycle() }
    }

    private fun findManifest(name: String): File? {
        val relative = listOf("Data/$name.atlas.json", "data/$name.atlas.json", "$name.atlas.json")
        return relative.asSequence().map { runCatching { root.resolve(it) }.getOrNull() }
            .filterNotNull().firstOrNull { it.isFile }
    }

    private fun frameKey(action: Int, frame: Int): Long =
        (action.toLong() shl 32) or (frame.toLong() and 0xffff_ffffL)
}
