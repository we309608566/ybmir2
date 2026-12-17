package com.mir.mobile.graphics

import android.util.Log

/** Fixed fallback order: original WIL/WIX, Crystal .Lib, then PNG atlas. */
class ProviderChain(
    wil: AssetProvider,
    crystalLib: AssetProvider,
    pngAtlas: AssetProvider
) {
    private val providers = listOf(wil, crystalLib, pngAtlas)

    fun frame(libId: String, action: Int, frame: Int): SpriteFrame? {
        val key = AssetKey(libId, action, frame)
        providers.forEachIndexed { index, provider ->
            val library = provider.lib(libId)
            if (library == null) {
                logFallback(key, provider, "library not found")
                return@forEachIndexed
            }
            val sprite = provider.frame(library, action, frame)
            if (sprite != null) return sprite
            logFallback(key, provider, "frame unavailable")
        }
        return null
    }

    fun palette(id: String): IntArray? {
        providers.forEach { provider ->
            val colors = provider.palette(id)
            if (colors != null) return colors
            Log.w(TAG, "asset fallback: lib=$id action=- frame=- provider=${provider.providerName} reason=palette unavailable")
        }
        return null
    }

    private fun logFallback(key: AssetKey, provider: AssetProvider, reason: String) {
        Log.w(TAG, "asset fallback: lib=${key.libId} action=${key.action} frame=${key.frame} provider=${provider.providerName} reason=$reason")
    }

    private companion object { const val TAG = "MirAssetProvider" }
}
