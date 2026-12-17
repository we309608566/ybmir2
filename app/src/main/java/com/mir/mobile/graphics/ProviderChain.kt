package com.mir.mobile.graphics

import android.graphics.Bitmap
import android.util.Log

data class ResolvedSprite(val provider: AssetProvider, val frame: SpriteFrame)

/** Fixed fallback order: original WIL/WIX, Crystal .Lib, then PNG atlas. */
class ProviderChain(
    wil: AssetProvider,
    crystalLib: AssetProvider,
    pngAtlas: AssetProvider
) {
    private val providers = listOf(wil, crystalLib, pngAtlas)

    fun resolve(libId: String, action: Int, frame: Int): ResolvedSprite? {
        val key = AssetKey(libId, action, frame)
        providers.forEach { provider ->
            val library = provider.lib(libId)
            if (library == null) {
                logFallback(key, provider, "library not found")
                return@forEach
            }
            val sprite = provider.frame(library, action, frame)
            if (sprite != null) return ResolvedSprite(provider, sprite)
            logFallback(key, provider, "frame unavailable")
        }
        return null
    }

    fun frame(libId: String, action: Int, frame: Int): SpriteFrame? =
        resolve(libId, action, frame)?.frame

    fun bitmap(sprite: ResolvedSprite): Bitmap? =
        (sprite.provider as? AssetBitmapProvider)?.bitmap(sprite.frame.textureKey)

    fun shadowBitmap(sprite: ResolvedSprite): Bitmap? =
        (sprite.provider as? AssetBitmapProvider)?.shadowBitmap(sprite.frame.textureKey)

    fun palette(id: String): IntArray? {
        providers.forEach { provider ->
            val colors = provider.palette(id)
            if (colors != null) return colors
            Log.w(TAG, "asset fallback: lib=$id action=- frame=- provider=${provider.providerName} reason=palette unavailable")
        }
        return null
    }

    fun clearDecoded(recycle: Boolean = true) {
        providers.forEach { provider ->
            when (provider) {
                is WilWixProvider -> provider.clearDecoded(recycle)
                is CrystalLibProvider -> provider.clearDecoded(recycle)
                is PngAtlasProvider -> provider.clearDecoded(recycle)
            }
        }
    }

    fun close() {
        clearDecoded()
        (providers.filterIsInstance<PngAtlasProvider>()).forEach { it.close() }
        (providers.filterIsInstance<CrystalLibProvider>()).forEach { it.close() }
    }

    private fun logFallback(key: AssetKey, provider: AssetProvider, reason: String) {
        Log.w(TAG, "asset fallback: lib=${key.libId} action=${key.action} frame=${key.frame} provider=${provider.providerName} reason=$reason")
    }

    private companion object { const val TAG = "MirAssetProvider" }
}
