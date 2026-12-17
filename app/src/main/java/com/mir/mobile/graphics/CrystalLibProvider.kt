package com.mir.mobile.graphics

import android.graphics.Bitmap
import android.graphics.Rect
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** Fallback provider wrapping the existing Crystal .Lib v2/v3 reader without changing it. */
class CrystalLibProvider(private val root: AssetRoot) : AssetProvider, AssetBitmapProvider {
    override val providerName: String = "Crystal Lib"
    private val libraries = ConcurrentHashMap<String, MirLibrary>()
    private val decoded = ConcurrentHashMap<String, DecodedImage>()

    override fun lib(id: String): AssetLibrary? {
        val normalized = id.substringBeforeLast('.', id).trim()
        if (normalized.isBlank()) return null
        val key = normalized.lowercase()
        if (libraries.containsKey(key)) return AssetLibrary(normalized)
        val file = findLibrary(normalized) ?: return null
        val library = runCatching { MirLibrary(file).also { it.initialize() } }.getOrNull() ?: return null
        libraries[key] = library
        return AssetLibrary(normalized)
    }

    override fun frame(lib: AssetLibrary, action: Int, frame: Int): SpriteFrame? {
        if (frame < 0) return null
        val library = libraries[lib.id.lowercase()] ?: return null
        val actionInfo = library.frames.firstOrNull { it.action == action }
        val index = if (actionInfo != null) {
            if (frame >= actionInfo.count) return null
            actionInfo.start + frame
        } else frame
        if (index !in 0 until library.count) return null
        val key = "${lib.id.lowercase()}:$index"
        val image = decoded[key] ?: runCatching { library.checkImage(index) }.getOrNull() ?: return null
        decoded.putIfAbsent(key, image)
        val h = image.header
        val mask = image.maskHeader?.let { Rect(it.x, it.y, it.x + it.width, it.y + it.height) }
        return SpriteFrame(h.x, h.y, h.width, h.height, mask, key)
    }

    override fun bitmap(textureKey: String): Bitmap? = decoded[textureKey]?.bitmap

    override fun shadowBitmap(textureKey: String): Bitmap? = decoded[textureKey]?.mask

    override fun palette(id: String): IntArray? = null

    fun clearDecoded(recycle: Boolean = true) {
        val values = decoded.values.toList()
        decoded.clear()
        if (recycle) {
            values.distinct().forEach {
                if (!it.bitmap.isRecycled) it.bitmap.recycle()
                it.mask?.let { mask -> if (!mask.isRecycled) mask.recycle() }
            }
            libraries.values.forEach { it.disposeAll() }
            libraries.clear()
        }
    }

    fun close() { clearDecoded(recycle = true) }

    private fun findLibrary(name: String): File? {
        val directories = listOf(File(root.directory, "Data"), File(root.directory, "data"), root.directory)
        for (directory in directories) {
            if (!directory.isDirectory) continue
            val file = directory.listFiles()?.firstOrNull {
                it.isFile && it.name.equals("$name.Lib", ignoreCase = true)
            }
            if (file != null) return file
        }
        return null
    }
}
