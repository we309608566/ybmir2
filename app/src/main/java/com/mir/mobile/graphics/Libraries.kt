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
    val login=linkedMapOf<String,MirLibrary>()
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
        val tasks=mutableListOf<Pair<String,File>>()
        singleNames.forEach { name -> tasks += name to resolveLib(name) }
        // Numbered groups are discovered from disk; absent optional files remain absent.
        val mapRoot=File(root,"Data")
        val numbered=mapRoot.listFiles()?.filter { it.isFile && it.extension.equals("Lib",true) }.orEmpty()
        numbered.forEach { f ->
            val match=Regex("^(\\d+)(.+)\\.Lib$",RegexOption.IGNORE_CASE).find(f.name)
            if(match!=null) tasks += f.nameWithoutExtension to f
        }
        count=tasks.size; progress.set(0)
        executor.execute {
            tasks.forEach { (name,file) ->
                runCatching {
                    val lib=MirLibrary(file).also { it.initialize() }
                    named[name]=lib
                    val slot=mapLibSlot(name)
                    if(slot in mapLibs.indices) mapLibs[slot]=lib
                }
                val done=progress.incrementAndGet()
                onProgress(done,count)
            }
            loaded=true
            onComplete()
        }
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