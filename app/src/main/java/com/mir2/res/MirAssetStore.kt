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
        val files = data.listFiles()?.filter { it.isFile && it.extension.equals("wzl", true) }.orEmpty()
        val indexes = data.listFiles()?.filter { it.isFile && it.extension.equals("wzx", true) }
            .orEmpty().associateBy { it.nameWithoutExtension.lowercase() }
        if (files.isEmpty()) Log.e(TAG, "No WZL libraries found under ${data.absolutePath}")
        files.sortedBy { it.name.lowercase() }.forEach { file ->
            try {
                val indexFile = indexes[file.nameWithoutExtension.lowercase()]
                    ?: throw FileNotFoundException("Companion WZX missing for ${file.name}")
                val index = Wzx.read(indexFile)
                val library = Wzl.open(file, index)
                opened[file.nameWithoutExtension] = library
                Log.i(TAG, "Opened WZL/WZX data=${file.name} index=${indexFile.name} frames=${library.entries.size} title=${index.title}")
            } catch (t: Throwable) {
                Log.e(TAG, "Unable to open WZL/WZX pair data=${file.name}", t)
            }
        }
        val legacyIndexes = data.listFiles()?.filter { it.isFile && it.extension.equals("wix", true) }.orEmpty()
        if (legacyIndexes.isNotEmpty()) {
            Log.w(TAG, "Legacy WIX indexes detected count=${legacyIndexes.size}; primary WZL path requires WZX")
        }
        return opened.toMap()
    }

    fun library(name: String): WzlLibrary? =
        opened.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value

    fun createFrameStore(): WzlFrameStore = WzlFrameStore(opened.toMap())

    companion object { private const val TAG = "Mir2AssetStore" }
}
