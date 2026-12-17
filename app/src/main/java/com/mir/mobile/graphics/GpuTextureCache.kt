package com.mir.mobile.graphics

import java.util.LinkedHashMap

/**
 * GL-thread-owned texture name cache. Call onContextLost when EGL replaces its context;
 * texture names are then discarded without issuing GL deletes against the lost context.
 */
class GpuTextureCache {
    private val textures = LinkedHashMap<String, Int>(16, 0.75f, true)

    fun get(textureKey: String): Int? = textures[textureKey]

    fun put(textureKey: String, textureId: Int) {
        require(textureKey.isNotBlank())
        require(textureId > 0)
        textures[textureKey] = textureId
    }

    fun remove(textureKey: String): Int? = textures.remove(textureKey)

    /** Must be called on the GL thread; deletion callback performs glDeleteTextures. */
    fun clear(deleteTexture: (Int) -> Unit) {
        textures.values.forEach(deleteTexture)
        textures.clear()
    }

    fun onContextLost() {
        textures.clear()
    }

    fun size(): Int = textures.size
}
