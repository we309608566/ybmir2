package com.mir.mobile.graphics

/** Primary provider for original WIL pixel data and WIX indexes. */
class WilWixProvider(private val root: AssetRoot) : AssetProvider {
    override val providerName: String = "WIL/WIX"
    override fun lib(id: String): AssetLibrary? = null
    override fun frame(lib: AssetLibrary, action: Int, frame: Int): SpriteFrame? = null
    override fun palette(id: String): IntArray? = null
}
