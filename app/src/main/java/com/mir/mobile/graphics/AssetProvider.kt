package com.mir.mobile.graphics

import android.graphics.Bitmap
import android.graphics.Rect

/** Stable lookup identity shared by all asset providers and caches. */
data class AssetKey(val libId: String, val action: Int, val frame: Int)

data class AssetLibrary(val id: String)

/** Renderer-facing frame metadata. Source format is deliberately not exposed. */
data class SpriteFrame(
    val x: Int,
    val y: Int,
    val w: Int,
    val h: Int,
    val shadowRect: Rect?,
    val textureKey: String
)

/** Provider contract. Implementations may return null when a resource is unavailable. */
interface AssetProvider {
    val providerName: String
    fun lib(id: String): AssetLibrary?
    fun frame(lib: AssetLibrary, action: Int, frame: Int): SpriteFrame?
    fun palette(id: String): IntArray?
}

/** Optional decoded-pixel access, kept separate from the renderer-facing frame contract. */
interface AssetBitmapProvider {
    fun bitmap(textureKey: String): Bitmap?
    fun shadowBitmap(textureKey: String): Bitmap? = null
}
