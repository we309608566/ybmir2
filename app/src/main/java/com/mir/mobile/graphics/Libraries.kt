package com.mir.mobile.graphics

import java.io.File
import android.graphics.Bitmap
import android.content.ComponentCallbacks2
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Central catalogue. Login libraries are loaded synchronously; all other .Lib files
 * are retained in the catalogue after background initialization.
 * Catalogue ordering follows Crystal Client/MirGraphics/Libraries.cs.
 */
class Libraries(private val root:File) {
    private val assetRoot = AssetRoot.fromDirectory(root)
    private val wilProvider = WilWixProvider(assetRoot)
    private val crystalProvider = CrystalLibProvider(assetRoot)
    private val pngProvider = PngAtlasProvider(assetRoot)
    val providerChain = ProviderChain(wilProvider, crystalProvider, pngProvider)
    private val frameCache = FrameCache()
    // All provider lookup, index reads and CPU decoding are serialized away from the GL thread.
    private val assetExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "MirAssetDecode").apply { isDaemon = true }
    }
    private val closed = AtomicBoolean(false)
    private val pendingAssets = ConcurrentHashMap.newKeySet<AssetKey>()
    private val resolvedAssets = ConcurrentHashMap<AssetKey, ResolvedSprite>()
    // Non-owning references: the provider owns and recycles decoded shadow bitmaps.
    private val shadowCache = ConcurrentHashMap<AssetKey, Bitmap>()
    private val resolvedShadowKeys = ConcurrentHashMap.newKeySet<AssetKey>()
    private val paletteCache = ConcurrentHashMap<String, IntArray>()
    private val pendingPalettes = ConcurrentHashMap.newKeySet<String>()

    /**
     * Requests resolution without blocking the caller. The first call schedules disk/index
     * work and returns null; later calls receive the completed frame metadata.
     */
    fun resolveSprite(libId:String, action:Int, frame:Int):ResolvedSprite? {
        if (closed.get()) return null
        val key=AssetKey(libId, action, frame)
        resolvedAssets[key]?.let { return it }
        scheduleAsset(key)
        return null
    }

    /** Returns a decoded CPU bitmap when ready; never performs disk I/O on the caller thread. */
    fun bitmap(libId:String, action:Int, frame:Int):Bitmap? {
        if (closed.get()) return null
        val key=AssetKey(libId, action, frame)
        frameCache.get(key)?.let { return it }
        // A cache miss must never trigger provider decoding on the render caller.
        // Re-resolve and decode on the dedicated asset worker, then publish to FrameCache.
        scheduleAsset(key)
        return null
    }

    fun shadowBitmap(libId:String, action:Int, frame:Int):Bitmap? {
        if (closed.get()) return null
        val key=AssetKey(libId, action, frame)
        shadowCache[key]?.let { return it }
        // A completed lookup with no shadow must not trigger a decode on every render.
        if (!resolvedShadowKeys.contains(key)) scheduleAsset(key)
        return null
    }

    /** Register an optional WIL action-to-flat-index range before requesting its frames. */
    fun registerWilActionRange(libId:String, action:Int, start:Int, count:Int) {
        wilProvider.registerActionRange(libId, action, start, count)
    }

    /** Palette reads are also deferred so a first-use lookup cannot block rendering. */
    fun palette(libId:String):IntArray? {
        if (closed.get()) return null
        paletteCache[libId]?.let { return it.copyOf() }
        if (pendingPalettes.add(libId)) {
            if (!submitAsset {
                try {
                    providerChain.palette(libId)?.let { paletteCache[libId] = it.copyOf() }
                } finally {
                    pendingPalettes.remove(libId)
                }
            }) pendingPalettes.remove(libId)
        }
        return null
    }

    private fun scheduleAsset(key:AssetKey) {
        if (closed.get() || !pendingAssets.add(key)) return
        if (!submitAsset {
            try {
                providerChain.resolve(key.libId, key.action, key.frame)?.let { resolved ->
                    resolvedAssets[key] = resolved
                    providerChain.bitmap(resolved)?.let { bitmap ->
                        frameCache.put(key, bitmap, takeOwnership=false)
                    }
                    providerChain.shadowBitmap(resolved)?.let { shadow ->
                        shadowCache[key] = shadow
                    }
                    resolvedShadowKeys.add(key)
                } ?: run {
                    // Resolution was attempted and no provider supplied this frame.
                    resolvedShadowKeys.add(key)
                }
            } finally {
                pendingAssets.remove(key)
            }
        }) pendingAssets.remove(key)
    }

    /** Submit safely so late render/lifecycle callbacks cannot leak pending keys after close. */
    private fun submitAsset(task: () -> Unit): Boolean {
        if (closed.get()) return false
        return try {
            assetExecutor.execute(task)
            true
        } catch (_: RejectedExecutionException) {
            false
        }
    }

    /**
     * Called from the host Activity pause callback. Drop CPU copies and provider-decoded
     * pixels while retaining cheap WIL/WIX indexes; next frame requests lazily decode again.
     * No GL calls occur here, so the host must separately clear GL names on its GL thread.
     */
    fun onPauseAssets() {
        // Serialize provider teardown behind in-flight decodes. Clearing from the
        // Activity thread could race a worker that is about to publish a decoded frame.
        runCatching {
            assetExecutor.execute {
                frameCache.onPause(recycleOwned=true)
                shadowCache.clear()
                resolvedShadowKeys.clear()
                resolvedAssets.clear()
                providerChain.clearDecoded(recycle=true)
            }
        }
    }

    fun onTrimMemoryAssets(level:Int) {
        // Cache accounting is synchronized; provider-owned images are cleared on the
        // same worker that resolves/decodes them to avoid a publish-after-clear race.
        frameCache.onTrimMemory(level)
        if(level>=ComponentCallbacks2.TRIM_MEMORY_MODERATE) {
            runCatching {
                assetExecutor.execute {
                    shadowCache.clear()
                    resolvedShadowKeys.clear()
                    resolvedAssets.clear()
                    providerChain.clearDecoded(recycle=true)
                }
            }
        }
    }
    private data class LoadTask(
        val name:String,
        val file:File,
        val mapSlot:Int=-1,
        val dataSlot:Int=-1
    )

    val login=linkedMapOf<String,MirLibrary>()
    val named=ConcurrentHashMap<String,MirLibrary>()
    val mapLibs:Array<MirLibrary?> = arrayOfNulls(400)
    /** Numbered Data libraries occupy the independent 0..39 catalogue segment. */
    val dataLibs:Array<MirLibrary?> = arrayOfNulls(40)
    val progress=AtomicInteger(0)
    @Volatile var count=0
        private set
    @Volatile var loaded=false
        private set
    private val executor=Executors.newSingleThreadExecutor()

    private val loginNames=listOf("ChrSel","Prguse","Prguse2","Prguse3","UI_32bit","Title")
    private val singleNames=listOf(
        "BuffIcon","Help","MMap","MapLinkIcon","MagIcon","MagIcon2","Magic","Magic2","Magic3","MagicC",
        "Effect","GuildSkill","Weather","Background","Dragon","Items","StateItem","DNItems",
        "Items_Tooltip_32bit","Deco","Monsters","Gates","Flags","Siege","NPCs","Mounts","Pets",
        "Fishing","Transform","TransformMounts","TransformEffect","TransformWeaponEffect",
        "CArmours","CHair","CWeapons","CWeaponEffect","CHumEffect","AArmours","AHair",
        "AWeaponsL","AWeaponsR","AHumEffect","ARArmours","ARHair","ARWeapons","ARWeaponsS","ARHumEffect"
    )

    fun loadLogin() {
        loginNames.forEach { name ->
            val lib=MirLibrary(resolveLib(name)).also { it.initialize() }
            login[name]=lib; named[name]=lib
        }
    }

    fun loadRemainingAsync(onProgress:(Int,Int)->Unit={ _, _ -> },onComplete:()->Unit={}) {
        val tasks=mutableListOf<LoadTask>()
        singleNames.forEach { name -> tasks += LoadTask(name,resolveLib(name)) }

        // Crystal's MapLibs indices are semantic slots, not filename prefixes.
        // Wemade Mir2: Tiles, Smtiles, Objects, Objects2..Objects27, Objects_32bit.
        val wemade=findDirectory("Map","WemadeMir2")
        addMapTask(tasks,wemade,"Tiles",0)
        addMapTask(tasks,wemade,"Smtiles",1)
        addMapTask(tasks,wemade,"Objects",2)
        for(i in 2..27) addMapTask(tasks,wemade,"Objects$i",i+1)
        addMapTask(tasks,wemade,"Objects_32bit",90)

        // Shanda Mir2: separate tile, small-tile and object banks.
        val shanda=findDirectory("Map","ShandaMir2")
        addMapTask(tasks,shanda,"Tiles",100)
        for(i in 2..10) addMapTask(tasks,shanda,"Tiles$i",99+i)
        addMapTask(tasks,shanda,"SmTiles",110)
        for(i in 2..10) addMapTask(tasks,shanda,"SmTiles$i",109+i)
        addMapTask(tasks,shanda,"Objects",120)
        for(i in 2..31) addMapTask(tasks,shanda,"Objects$i",119+i)
        addMapTask(tasks,shanda,"AniTiles1",190)

        // Wemade/Shanda Mir3 occupy the remaining 200..399 map-library slots.
        val wemade3=findDirectory("Map","WemadeMir3")
        addMapTask(tasks,wemade3,"Tiles",200)
        addMapTask(tasks,wemade3,"Smtiles",201)
        addMapTask(tasks,wemade3,"Objects",202)
        for(i in 2..27) addMapTask(tasks,wemade3,"Objects$i",i+201)
        addMapTask(tasks,wemade3,"Objects_32bit",290)

        val shanda3=findDirectory("Map","ShandaMir3")
        addMapTask(tasks,shanda3,"Tiles",300)
        for(i in 2..10) addMapTask(tasks,shanda3,"Tiles$i",299+i)
        addMapTask(tasks,shanda3,"SmTiles",310)
        for(i in 2..10) addMapTask(tasks,shanda3,"SmTiles$i",309+i)
        addMapTask(tasks,shanda3,"Objects",320)
        for(i in 2..31) addMapTask(tasks,shanda3,"Objects$i",319+i)
        addMapTask(tasks,shanda3,"AniTiles1",390)

        // Keep support for numbered Data libraries in their independent 0..39 segment.
        val dataRoot=findDirectory("Data")
        dataRoot.listFiles()?.filter { it.isFile && it.extension.equals("Lib",true) }.orEmpty()
            .forEach { file ->
                val match=Regex("^(\\d+)(.+)\\.Lib$",RegexOption.IGNORE_CASE).find(file.name)
                if(match!=null) {
                    val slot=match.groupValues[1].toIntOrNull() ?: -1
                    tasks += LoadTask(file.nameWithoutExtension,file,dataSlot=slot.takeIf { it in 0..39 } ?: -1)
                }
            }

        count=tasks.size; progress.set(0)
        executor.execute {
            tasks.forEach { task ->
                runCatching {
                    val lib=MirLibrary(task.file).also { it.initialize() }
                    named[task.name]=lib
                    if(task.mapSlot in mapLibs.indices) mapLibs[task.mapSlot]=lib
                    if(task.dataSlot in dataLibs.indices) dataLibs[task.dataSlot]=lib
                }
                val done=progress.incrementAndGet()
                onProgress(done,count)
            }
            loaded=true
            onComplete()
        }
    }

    private fun findDirectory(vararg parts:String):File {
        var current=root
        for(part in parts) {
            val next=current.listFiles()?.firstOrNull { it.isDirectory && it.name.equals(part,true) }
                ?: File(current,part)
            current=next
        }
        return current
    }

    private fun addMapTask(tasks:MutableList<LoadTask>,directory:File,name:String,slot:Int) {
        val file=findLibraryFile(directory,name) ?: return
        tasks += LoadTask("Map/${directory.name}/$name",file,slot)
    }

    private fun findLibraryFile(directory:File,name:String):File? {
        if(!directory.isDirectory)return null
        val direct=directory.listFiles()?.firstOrNull { it.isFile && it.name.equals("$name.Lib",true) }
        return direct
    }

    /** First numeric token is the array index; missing numbers are left as null slots. */
    fun scanNumbered(directory:File,prefix:String,suffix:String=".Lib"):List<File?> {
        val found=directory.listFiles()?.mapNotNull { file ->
            if(!file.isFile || !file.name.endsWith(suffix,true)) return@mapNotNull null
            val stem=file.name.dropLast(suffix.length)
            if(!stem.startsWith(prefix,true)) return@mapNotNull null
            val tail=stem.substring(prefix.length)
            val digits=Regex("^(\\d+)").find(tail)?.groupValues?.get(1) ?: return@mapNotNull null
            digits.toIntOrNull()?.let { it to file }
        }.orEmpty().sortedBy { it.first }
        if(found.isEmpty())return emptyList()
        val result=MutableList<File?>((found.last().first)+1){null}
        found.forEach { (index,file) -> if(index in result.indices)result[index]=file }
        return result
    }

    private fun mapLibSlot(name:String):Int {
        val m=Regex("^(\\d{1,3})").find(name) ?: return -1
        return m.groupValues[1].toIntOrNull() ?: -1
    }
    private fun resolveLib(name:String):File {
        val data=findDirectory("Data")
        val direct=File(data,"$name.Lib")
        if(direct.isFile)return direct
        val match=data.listFiles()?.firstOrNull { it.isFile && it.name.equals("$name.Lib",true) }
        return match ?: direct
    }
    fun close() {
        if (!closed.compareAndSet(false, true)) return
        executor.shutdownNow()
        assetExecutor.shutdownNow()
        pendingAssets.clear()
        pendingPalettes.clear()
        shadowCache.clear()
        resolvedShadowKeys.clear()
        resolvedAssets.clear()
        paletteCache.clear()
        frameCache.clear(recycleOwned=true)
        providerChain.close()
        (named.values+login.values).distinct().forEach { it.disposeAll() }
        named.clear(); login.clear(); mapLibs.fill(null); dataLibs.fill(null)
    }
}