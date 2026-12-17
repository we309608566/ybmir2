package com.mir.mobile.graphics

import java.util.LinkedHashMap

/**
 * CPU-side decoded image cache. Successful draws extend cleanTime; a one-second
 * caller tick evicts expired entries. Capacity pressure evicts least-recently-used
 * entries rather than flushing the entire cache.
 */
class TextureCache(private val cleanDelayMs:Long=30_000L,private val capacity:Int=512) {
    data class Key(val library:String,val index:Int)
    data class Entry(val image:DecodedImage,var cleanTime:Long)
    private val entries=LinkedHashMap<Key,Entry>(16,0.75f,true)

    @Synchronized fun touch(key:Key,image:DecodedImage,now:Long=System.currentTimeMillis()) {
        val old=entries[key]
        if(old!=null) {
            old.cleanTime=now+cleanDelayMs
            if(old.image!==image) recycle(old.image)
        } else entries[key]=Entry(image,now+cleanDelayMs)
        trimCapacity()
    }
    @Synchronized fun get(key:Key,now:Long=System.currentTimeMillis()):DecodedImage? {
        val entry=entries[key] ?: return null
        entry.cleanTime=now+cleanDelayMs
        return entry.image
    }
    @Synchronized fun clean(now:Long=System.currentTimeMillis()) {
        val iterator=entries.entries.iterator()
        while(iterator.hasNext()) {
            val entry=iterator.next()
            if(entry.value.cleanTime<now) { recycle(entry.value.image); iterator.remove() }
        }
        trimCapacity()
    }
    @Synchronized fun clear() {
        entries.values.forEach { recycle(it.image) }
        entries.clear()
    }
    @Synchronized fun size()=entries.size
    private fun trimCapacity() {
        while(entries.size>capacity) {
            val iterator=entries.entries.iterator()
            if(!iterator.hasNext())break
            val eldest=iterator.next()
            recycle(eldest.value.image); iterator.remove()
        }
    }
    private fun recycle(image:DecodedImage) {
        if(!image.bitmap.isRecycled)image.bitmap.recycle()
        image.mask?.let { if(!it.isRecycled)it.recycle() }
    }
}