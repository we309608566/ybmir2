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

    fun openLibraries(): Map<String, WzlLibrary> {
        val data = File(requireRoot(), "Data")
        if (!data.isDirectory) throw FileNotFoundException("Mir2 Data directory missing: ${data.absolutePath}")
        val files = data.listFiles()?.filter { it.isFile && it.extension.equals("wzl", true) }.orEmpty()
        if (files.isEmpty()) Log.e(TAG, "No WZL libraries found under ${data.absolutePath}")
        files.sortedBy { it.name.lowercase() }.forEach { file ->
            try {
                val library = Wzl.open(file)
                opened[file.nameWithoutExtension] = library
                val tag = library.versionTag.joinToString("") { "%02X".format(it) }
                Log.i(TAG, "Opened WZL name=${file.name} version=$tag entries=${library.entries.size}")
            } catch (t: Throwable) {
                Log.e(TAG, "Unable to open WZL file=${file.name}", t)
            }
        }
        data.listFiles()?.filter { it.isFile && it.extension.equals("wix", true) }?.forEach { indexFile ->
            try {
                val index = Wix.read(indexFile)
                val matching = opened[indexFile.nameWithoutExtension]
                if (matching != null && matching.entries.size != index.size) {
                    Log.e(TAG, "WIX/WZL count mismatch name=${indexFile.name} wix=${index.size} wzl=${matching.entries.size}")
                } else {
                    Log.i(TAG, "Read WIX name=${indexFile.name} title=${index.title} entries=${index.size}")
                }
            } catch (t: Throwable) {
                Log.e(TAG, "Unable to read WIX file=${indexFile.name}", t)
            }
        }
        return opened.toMap()
    }

    fun library(name: String): WzlLibrary? = opened[name]
    fun createFrameStore(): WzlFrameStore = WzlFrameStore(opened.toMap())
    fun dataDirectory(): File = File(requireRoot(), "Data")
    fun mapDirectory(): File = File(requireRoot(), "Map")
    fun soundDirectory(): File = File(requireRoot(), "Sound")
    fun musicDirectory(): File = File(requireRoot(), "Music")

    companion object { private const val TAG = "Mir2AssetStore" }
}
