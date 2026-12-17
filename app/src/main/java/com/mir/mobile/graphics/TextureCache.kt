package com.mir.mobile.graphics

import java.util.concurrent.ConcurrentHashMap

/** One-second expiry sweep; texture handles are owned by RenderDevice. */
class TextureCache(private val cleanDelayMs:Long=30_000L,private val capacity:Int=512) {
    data class Key(val library:String,val index:Int)
    data class Entry(val image:DecodedImage,var cleanTime:Long)
    private val entries=ConcurrentHashMap<Key,Entry>()
    fun touch(key:Key,image:DecodedImage,now:Long=System.currentTimeMillis()) {
        entries[key]?.cleanTime=now+cleanDelayMs ?: run { entries[key]=Entry(image,now+cleanDelayMs) }
        if(entries.size>capacity) clean(now,force=true)
    }
    fun get(key:Key,now:Long=System.currentTimeMillis()):DecodedImage? = entries[key]?.also { it.cleanTime=now+cleanDelayMs }?.image
    fun clean(now:Long=System.currentTimeMillis(),force:Boolean=false) {
        entries.entries.filter { force || it.value.cleanTime<now }.forEach { (k,v) ->
            if(entries.remove(k,v)) { v.image.bitmap.recycle(); v.image.mask?.recycle() }
        }
    }
    fun clear()=clean(Long.MAX_VALUE,true)
}