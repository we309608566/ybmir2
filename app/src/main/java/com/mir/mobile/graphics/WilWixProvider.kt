package com.mir.mobile.graphics

import android.graphics.Bitmap
import android.graphics.Rect
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** Primary provider for paired legacy WIL/WIX libraries. Decoding is lazy per requested frame. */
class WilWixProvider(private val root: AssetRoot) : AssetProvider, AssetBitmapProvider {
    override val providerName: String = "WIL/WIX"

    private data class Entry(val reader: WilReader)
    private data class ActionRange(val start: Int, val count: Int)
    private val libraries = ConcurrentHashMap<String, Entry>()
    private val actionRanges = ConcurrentHashMap<String, ConcurrentHashMap<Int, ActionRange>>()
    private val decoded = ConcurrentHashMap<String, WilReader.Frame>()

    /**
     * Optional caller-supplied action table for WIL libraries, whose WIX index itself
     * is flat and does not carry Crystal-style action records.
     */
    fun registerActionRange(libId: String, action: Int, start: Int, count: Int) {
        require(action >= 0 && start >= 0 && count > 0)
        val key = libId.substringBeforeLast('.', libId).trim().lowercase()
        require(key.isNotBlank())
        actionRanges.computeIfAbsent(key) { ConcurrentHashMap() }[action] = ActionRange(start, count)
    }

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
        // WIX is a flat image index. Use a registered action range when the caller
        // has animation metadata; otherwise preserve the legacy absolute-index behavior.
        val range = actionRanges[lib.id.lowercase()]?.get(action)
        if (range != null && frame >= range.count) return null
        val index = (range?.start ?: 0) + frame
        val key = "${lib.id.lowercase()}:$index"
        val frameData = decoded[key] ?: runCatching {
            entry.reader.decode(index)
        }.getOrNull()?.let { fresh ->
            val existing = decoded.putIfAbsent(key, fresh)
            if (existing != null) {
                // A parallel request won the cache race; release this unused decode.
                if (!fresh.bitmap.isRecycled) fresh.bitmap.recycle()
                fresh.shadow?.let { if (!it.isRecycled) it.recycle() }
                existing
            } else fresh
        } ?: return null
        val shadowRect = frameData.shadow?.let { Rect(0, 0, frameData.width, frameData.height) }
        return SpriteFrame(frameData.x, frameData.y, frameData.width, frameData.height, shadowRect, key)
    }

    /** CPU bitmap lookup used by the upload stage; GL upload must remain on the GL thread. */
    override fun bitmap(textureKey: String): Bitmap? = decoded[textureKey]?.bitmap

    override fun shadowBitmap(textureKey: String): Bitmap? = decoded[textureKey]?.shadow

    override fun palette(id: String): IntArray? {
        val library = lib(id) ?: return null
        return libraries[library.id.lowercase()]?.reader?.palette?.copyOf()
    }

    fun clearDecoded(recycle: Boolean = true) {
        val values = decoded.values.toList()
        decoded.clear()
        if (recycle) values.distinct().forEach {
            if (!it.bitmap.isRecycled) it.bitmap.recycle()
            it.shadow?.let { shadow -> if (!shadow.isRecycled) shadow.recycle() }
        }
    }

    /** Release provider-held indexes and decoded frames during catalogue shutdown. */
    fun close() {
        clearDecoded(recycle = true)
        libraries.clear()
        actionRanges.clear()
    }

    private fun findFile(name: String, extension: String): File? {
        // Qualified IDs such as Map/WemadeMir2/Tiles resolve within the same asset root.
        if (name.contains('/')) {
            return root.find("$name.$extension")
        }
        return root.find("Data/$name.$extension")
            ?: root.find("$name.$extension")
    }
}
