package com.mir2.res

import android.util.Log
import java.io.File
import java.io.FileNotFoundException

class MirAssetStore(private val root: File = File("/storage/emulated/0/mir2")) {
    private val opened = linkedMapOf<String, WilLibrary>()

    fun requireRoot(): File {
        if (!root.isDirectory) throw FileNotFoundException("Mir2 resource root missing: ${root.absolutePath}")
        return root
    }

    private fun findDirectory(vararg names: String): File {
        val children = requireRoot().listFiles()?.filter { it.isDirectory }.orEmpty()
        return names.firstNotNullOfOrNull { expected ->
            children.firstOrNull { it.name.equals(expected, ignoreCase = true) }
        } ?: File(requireRoot(), names.first())
    }

    fun dataDirectory(): File = findDirectory("data")
    fun mapDirectory(): File = findDirectory("map")
    fun soundDirectory(): File = findDirectory("wav", "sound")
    fun musicDirectory(): File = findDirectory("music")

    fun openLibraries(): Map<String, WilLibrary> {
        val data = dataDirectory()
        if (!data.isDirectory) throw FileNotFoundException("Mir2 data directory missing: ${data.absolutePath}")
        val files = data.walkTopDown().filter {
            it.isFile && it.extension.equals("wil", ignoreCase = true)
        }.sortedBy { it.absolutePath.lowercase() }.toList()
        if (files.isEmpty()) throw FileNotFoundException("No official WIL libraries found under ${data.absolutePath}")

        files.forEach { wilFile ->
            val wixFile = wilFile.parentFile?.listFiles()?.firstOrNull {
                it.isFile && it.nameWithoutExtension.equals(wilFile.nameWithoutExtension, ignoreCase = true) &&
                    it.extension.equals("wix", ignoreCase = true)
            } ?: run {
                Log.e(TAG, "Companion WIX missing for ${wilFile.absolutePath}")
                return@forEach
            }
            try {
                val library = Wil.open(wilFile, wixFile)
                val key = wilFile.nameWithoutExtension
                if (opened.keys.any { it.equals(key, true) }) {
                    Log.w(TAG, "Duplicate WIL library name=$key path=${wilFile.absolutePath}; keeping first")
                } else {
                    opened[key] = library
                    Log.i(TAG, "Opened WIL/WIX name=$key frames=${library.imageCount} title=${library.title}")
                }
            } catch (t: Throwable) {
                Log.e(TAG, "Unable to open WIL/WIX pair wil=${wilFile.absolutePath} wix=${wixFile.absolutePath}", t)
            }
        }
        val expectedLibraries = listOf("Tiles", "SmTiles", "Objects", "ChrSel", "Prguse", "Prguse2", "Hum")
        val missing = expectedLibraries.filterNot { expected -> opened.keys.any { it.equals(expected, true) } }
        if (missing.isNotEmpty()) Log.w(TAG, "Expected WIL libraries missing: ${missing.joinToString()}")
        if (opened.isEmpty()) throw IllegalStateException("No valid WIL/WIX library pairs found in ${data.absolutePath}")
        return opened.toMap()
    }

    fun library(name: String): WilLibrary? =
        opened.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value

    fun createFrameStore(): WilFrameStore = WilFrameStore(opened.toMap())

    companion object { private const val TAG = "Mir2AssetStore" }
}
