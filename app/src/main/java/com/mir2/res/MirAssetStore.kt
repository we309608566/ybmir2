package com.mir2.res

import android.util.Log
import java.io.File
import java.io.FileNotFoundException

class MirAssetStore(private val root: File = File("/sdcard/mir2")) {
    private val opened = linkedMapOf<String, WzlLibrary>()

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

    fun openLibraries(): Map<String, WzlLibrary> {
        val data = dataDirectory()
        if (!data.isDirectory) throw FileNotFoundException("Mir2 data directory missing: ${data.absolutePath}")
        val map = mapDirectory()
        val roots = listOf(map, data).filter { it.isDirectory }
        val files = roots.flatMap { root ->
            root.walkTopDown().filter { it.isFile && it.extension.equals("wzl", true) }.toList()
        }.distinctBy { it.absolutePath }
        if (files.isEmpty()) Log.e(TAG, "No WZL libraries found under ${data.absolutePath} or ${map.absolutePath}")
        files.sortedWith(compareBy<File> { if (it.absolutePath.contains("WemadeMir2", true)) 0 else 1 }.thenBy { it.absolutePath.lowercase() }).forEach { file ->
            try {
                val indexFile = file.parentFile?.listFiles()?.firstOrNull {
                    it.isFile && it.nameWithoutExtension.equals(file.nameWithoutExtension, true) &&
                        it.extension.equals("wzx", true)
                } ?: throw FileNotFoundException("Companion WZX missing for ${file.absolutePath}")
                val index = Wzx.read(indexFile)
                val library = Wzl.open(file, index)
                val key = file.nameWithoutExtension
                if (opened.keys.any { it.equals(key, true) }) {
                    Log.w(TAG, "Duplicate WZL library name=$key path=${file.absolutePath}; keeping first loaded library")
                } else {
                    opened[key] = library
                    Log.i(TAG, "Opened WZL/WZX name=$key data=${file.absolutePath} frames=${library.entries.size} title=${index.title}")
                }
            } catch (t: Throwable) {
                Log.e(TAG, "Unable to open WZL/WZX pair data=${file.absolutePath}", t)
            }
        }
        val legacyIndexes = roots.flatMap { root ->
            root.walkTopDown().filter { it.isFile && it.extension.equals("wix", true) }.toList()
        }
        if (legacyIndexes.isNotEmpty()) {
            Log.w(TAG, "Legacy WIX indexes detected count=${legacyIndexes.size}; primary WZL path requires WZX")
        }
        val expectedLibraries = listOf("Tiles", "SmTiles", "Objects", "ChrSel", "Prguse", "Prguse2", "Hum")
        expectedLibraries.filterNot { expected -> opened.keys.any { it.equals(expected, true) } }
            .forEach { missing -> Log.w(TAG, "Expected WZL library not found: $missing") }
        return opened.toMap()
    }

    fun library(name: String): WzlLibrary? =
        opened.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value

    fun createFrameStore(): WzlFrameStore = WzlFrameStore(opened.toMap())

    companion object { private const val TAG = "Mir2AssetStore" }
}
