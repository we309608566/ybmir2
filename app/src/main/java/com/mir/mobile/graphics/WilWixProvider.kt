package com.mir.mobile.graphics

import android.graphics.Bitmap
import android.graphics.Rect
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** Primary provider for paired legacy WIL/WIX libraries. Decoding is lazy per requested frame. */
class WilWixProvider(private val root: AssetRoot) : AssetProvider, AssetBitmapProvider {
    override val providerName: String = "WIL/WIX"

    private data class Entry(val reader: WilReader)
    private val libraries = ConcurrentHashMap<String, Entry>()
    private val decoded = ConcurrentHashMap<String, Bitmap>()

    override fun lib(id: String): AssetLibrary? {
        val normalized = id.substringBeforeLast('.', id).trim()
        if (normalized.isBlank()) return null
        if (libraries.containsKey(normalized.lowercase())) return AssetLibrary(normalized)
        val wil = findFile(normalized, "wil") ?: return null
        val wix = findFile(normalized, "wix") ?: return null
        val reader = runCatching { WilReader.open(wil, wix, compressed = true) }.getOrNull() ?: return null
        libraries[normalized.lowercase()] = Entry(reader)
        return AssetLibrary(normalized)
    }

    override fun frame(lib: AssetLibrary, action: Int, frame: Int): SpriteFrame? {
        if (frame < 0) return null
        val entry = libraries[lib.id.lowercase()] ?: return null
        // WIL/WIX is a flat image index; action remains part of the cache identity for callers
        // whose action table has already resolved the absolute frame number.
        val index = frame
        val key = "${lib.id.lowercase()}:$index"
        val bitmap = decoded[key] ?: runCatching {
            entry.reader.decode(index).bitmap
        }.getOrNull() ?: return null
        decoded.putIfAbsent(key, bitmap)
        return SpriteFrame(0, 0, bitmap.width, bitmap.height, null, key)
    }

    /** CPU bitmap lookup used by the upload stage; GL upload must remain on the GL thread. */
    override fun bitmap(textureKey: String): Bitmap? = decoded[textureKey]

    override fun palette(id: String): IntArray? {
        val library = lib(id) ?: return null
        return libraries[library.id.lowercase()]?.reader?.palette?.copyOf()
    }

    fun clearDecoded(recycle: Boolean = true) {
        val values = decoded.values.toList()
        decoded.clear()
        if (recycle) values.distinct().forEach { if (!it.isRecycled) it.recycle() }
    }

    /** Release provider-held indexes and decoded frames during catalogue shutdown. */
    fun close() {
        clearDecoded(recycle = true)
        libraries.clear()
    }

    private fun findFile(name: String, extension: String): File? {
        val candidates = listOf(
            File(root.directory, "Data"),
            File(root.directory, "data"),
            root.directory
        )
        for (directory in candidates) {
            if (!directory.isDirectory) continue
            val match = directory.listFiles()?.firstOrNull {
                it.isFile && it.name.equals("$name.$extension", ignoreCase = true)
            }
            if (match != null) return match
        }
        return null
    }
}
