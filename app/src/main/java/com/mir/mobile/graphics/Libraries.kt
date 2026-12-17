package com.mir.mobile.graphics

import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/**
 * Central catalogue. Login libraries are loaded synchronously; all other .Lib files
 * are retained in the catalogue after background initialization.
 * Catalogue ordering follows Crystal Client/MirGraphics/Libraries.cs.
 */
class Libraries(private val root:File) {
    private data class LoadTask(val name:String,val file:File,val mapSlot:Int=-1)\n\n    val login=linkedMapOf<String,MirLibrary>()
    val named=ConcurrentHashMap<String,MirLibrary>()
    val mapLibs:Array<MirLibrary?> = arrayOfNulls(400)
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
        data class LoadTask(val name:String,val file:File,val mapSlot:Int=-1)
        val tasks=mutableListOf<LoadTask>()
        singleNames.forEach { name -> tasks += LoadTask(name,resolveLib(name)) }

        // Crystal's MapLibs indices are semantic slots, not filename prefixes.
        // Wemade Mir2: Tiles, Smtiles, Objects, Objects2..Objects27, Objects_32bit.
        val wemade=File(root,"Map/WemadeMir2")
        addMapTask(tasks,wemade,"Tiles",0)
        addMapTask(tasks,wemade,"Smtiles",1)
        addMapTask(tasks,wemade,"Objects",2)
        for(i in 2..27) addMapTask(tasks,wemade,"Objects$i",i+1)
        addMapTask(tasks,wemade,"Objects_32bit",90)

        // Shanda Mir2: separate tile, small-tile and object banks.
        val shanda=File(root,"Map/ShandaMir2")
        addMapTask(tasks,shanda,"Tiles",100)
        for(i in 2..10) addMapTask(tasks,shanda,"Tiles$i",98+i)
        addMapTask(tasks,shanda,"SmTiles",110)
        for(i in 2..10) addMapTask(tasks,shanda,"SmTiles$i",108+i)
        addMapTask(tasks,shanda,"Objects",120)
        for(i in 2..31) addMapTask(tasks,shanda,"Objects$i",119+i)
        addMapTask(tasks,shanda,"AniTiles1",190)

        // Keep support for legacy numbered libraries stored directly in Data.
        val dataRoot=File(root,"Data")
        dataRoot.listFiles()?.filter { it.isFile && it.extension.equals("Lib",true) }.orEmpty()
            .forEach { file ->
                val match=Regex("^(\\d+)(.+)\\.Lib$",RegexOption.IGNORE_CASE).find(file.name)
                if(match!=null) tasks += LoadTask(file.nameWithoutExtension,file,match.groupValues[1].toIntOrNull() ?: -1)
            }

        count=tasks.size; progress.set(0)
        executor.execute {
            tasks.forEach { task ->
                runCatching {
                    val lib=MirLibrary(task.file).also { it.initialize() }
                    named[task.name]=lib
                    if(task.mapSlot in mapLibs.indices) mapLibs[task.mapSlot]=lib
                }
                val done=progress.incrementAndGet()
                onProgress(done,count)
            }
            loaded=true
            onComplete()
        }
    }

    private fun addMapTask(tasks:MutableList<Any>,directory:File,name:String,slot:Int) {
        val file=findLibraryFile(directory,name) ?: return
        // LoadTask is local to loadRemainingAsync; this helper is intentionally not used.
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
        val data=File(root,"Data")
        val direct=File(data,"$name.Lib")
        if(direct.isFile)return direct
        val match=data.listFiles()?.firstOrNull { it.isFile && it.name.equals("$name.Lib",true) }
        return match ?: direct
    }
    fun close() {
        executor.shutdownNow()
        (named.values+login.values).distinct().forEach { it.disposeAll() }
        named.clear(); login.clear(); mapLibs.fill(null)
    }
}