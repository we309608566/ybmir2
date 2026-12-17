package com.mir.mobile.graphics

/** Optional atlas provider, evaluated only after WIL/WIX and Crystal Lib. */
class PngAtlasProvider(private val root: AssetRoot) : AssetProvider {
    override val providerName: String = "PNG atlas"
    override fun lib(id: String): AssetLibrary? = null
    override fun frame(lib: AssetLibrary, action: Int, frame: Int): SpriteFrame? = null
    override fun palette(id: String): IntArray? = null
}
