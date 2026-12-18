package com.mir2.res

import android.graphics.Bitmap
import android.util.Log
import java.util.concurrent.ConcurrentHashMap

/**
 * Asset fallback is deliberately exact-library only. A frame number from a different
 * library can be a valid but unrelated picture, which is worse than showing no frame.
 */
class FallbackChain(libraries: Map<String, WzlLibrary>) {
    private val libraries = libraries.entries.associate { it.key.lowercase() to it.value }
    private val reportedMissingLibraries = ConcurrentHashMap.newKeySet<String>()
    private val reportedMissingFrames = ConcurrentHashMap.newKeySet<String>()

    fun resolve(libraryName: String, handle: Int, decoder: (WzlLibrary, Int) -> Bitmap?): Bitmap? {
        val key = libraryName.lowercase()
        val requested = libraries[key]
        if (requested == null) {
            if (reportedMissingLibraries.add(key)) Log.e(TAG, "Library missing name=$libraryName")
            return null
        }
        return decoder(requested, handle).also { bitmap ->
            if (bitmap == null && reportedMissingFrames.add("$key:$handle")) {
                Log.w(TAG, "Exact frame missing library=$libraryName handle=$handle")
            }
        }
    }

    companion object { private const val TAG = "Mir2Fallback" }
}
