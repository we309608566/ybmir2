package com.mir.mobile.graphics

/** Fallback provider wrapping the existing Crystal .Lib v2/v3 reader in a later step. */
class CrystalLibProvider(private val root: AssetRoot) : AssetProvider {
    override val providerName: String = "Crystal Lib"
    override fun lib(id: String): AssetLibrary? = null
    override fun frame(lib: AssetLibrary, action: Int, frame: Int): SpriteFrame? = null
    override fun palette(id: String): IntArray? = null
}
