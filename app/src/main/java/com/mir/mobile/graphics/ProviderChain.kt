package com.mir.mobile.graphics

import android.graphics.Bitmap
import android.util.Log

data class ResolvedSprite(val provider: AssetProvider, val frame: SpriteFrame)

/**
 * The migration baseline is the official paired WIL/WIX format only.
 * Crystal .Lib and PNG atlas providers are deliberately not registered as
 * fallbacks: a missing WIL/WIX library or frame must remain visible as missing,
 * rather than silently rendering a different format.
 */
class ProviderChain(private val wil: AssetProvider) {
    fun resolve(libId: String, action: Int, frame: Int): ResolvedSprite? {
        val key = AssetKey(libId, action, frame)
        val library = wil.lib(libId)
        if (library == null) {
            logMissing(key, "WIL/WIX library pair not found")
            return null
        }
        val sprite = wil.frame(library, action, frame)
        if (sprite == null) {
            logMissing(key, "WIL/WIX frame unavailable")
            return null
        }
        return ResolvedSprite(wil, sprite)
    }

    fun frame(libId: String, action: Int, frame: Int): SpriteFrame? =
        resolve(libId, action, frame)?.frame

    fun bitmap(sprite: ResolvedSprite): Bitmap? =
        (sprite.provider as? AssetBitmapProvider)?.bitmap(sprite.frame.textureKey)

    fun shadowBitmap(sprite: ResolvedSprite): Bitmap? =
        (sprite.provider as? AssetBitmapProvider)?.shadowBitmap(sprite.frame.textureKey)

    fun palette(id: String): IntArray? = wil.lib(id)?.let { wil.palette(id) }

    fun clearDecoded(recycle: Boolean = true) {
        (wil as? WilWixProvider)?.clearDecoded(recycle)
    }

    fun close() {
        (wil as? WilWixProvider)?.close()
    }

    private fun logMissing(key: AssetKey, reason: String) {
        Log.w(TAG, "WIL/WIX asset missing: lib=${key.libId} action=${key.action} frame=${key.frame} reason=$reason")
    }

    private companion object { const val TAG = "MirAssetProvider" }
}
