package com.mir2.res

import android.graphics.Bitmap
import android.util.Log

class FallbackChain(libraries: Map<String, WzlLibrary>) {
    private val libraries = libraries.entries.associate { it.key.lowercase() to it.value }
    fun resolve(libraryName: String, handle: Int, decoder: (WzlLibrary, Int) -> Bitmap?): Bitmap? {
        val requested = libraries[libraryName.lowercase()]
        if (requested != null) {
            decoder(requested, handle)?.let {
                Log.d(TAG, "fallback=exact handle=$handle library=$libraryName")
                return it
            }
            Log.w(TAG, "fallback=exact-miss handle=$handle library=$libraryName")
            for (adjacent in listOf(handle - 1, handle + 1)) {
                if (adjacent < 0) continue
                val bitmap = decoder(requested, adjacent)
                if (bitmap != null) {
                    Log.w(TAG, "fallback=adjacent handle=$handle selected=$adjacent library=$libraryName")
                    return bitmap
                }
            }
        } else {
            Log.e(TAG, "Library missing name=$libraryName")
        }
        val categoryOrder = when {
            libraryName.contains("tile", true) -> listOf("Tiles", "SmTiles")
            libraryName.contains("prguse", true) || libraryName.contains("ui", true) ->
                listOf("Prguse", "Prguse2", "Prguse3")
            else -> emptyList()
        }
        for (name in categoryOrder) {
            val lib = libraries[name.lowercase()] ?: continue
            val bitmap = decoder(lib, handle)
            if (bitmap != null) {
                Log.w(TAG, "fallback=category requested=$libraryName selected=$name handle=$handle")
                return bitmap
            }
        }
        Log.e(TAG, "fallback=none handle=$handle library=$libraryName reason=no-decodable-entry")
        return null
    }

    companion object { private const val TAG = "Mir2Fallback" }
}
