package com.mir.mobile.graphics

import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/** Library catalogue and loading policy aligned to Crystal Client/MirGraphics/MLibrary.cs. */
class Libraries(private val root:File) {
    val login=linkedMapOf<String,MirLibrary>()
    val progress=AtomicInteger(0)
    @Volatile var count=0
        private set
    @Volatile var loaded=false
        private set
    private val executor=Executors.newSingleThreadExecutor()
    fun loadLogin() {
        val names=listOf("ChrSel","Prguse","Prguse2","Prguse3","UI_32bit","Title")
        names.forEach { name -> login[name]=MirLibrary(File(root,"Data/$name.Lib")).also { it.initialize() } }
    }
    fun loadRemainingAsync(names:List<String>,onProgress:(Int,Int)->Unit={},onComplete:()->Unit={}) {
        count=names.size; progress.set(0)
        executor.execute {
            names.forEach { name ->
                runCatching { MirLibrary(File(root,"Data/$name.Lib")).initialize() }
                val p=progress.incrementAndGet(); onProgress(p,count)
            }
            loaded=true; onComplete()
        }
    }
    fun scanNumbered(directory:File,suffix:String,padding:Int,tail:String=""):List<File> {
        val files=directory.listFiles()?.filter { it.isFile && it.name.endsWith("$tail$suffix",true) }.orEmpty()
        val numbered=files.mapNotNull { f -> Regex("^(\\d+)").find(f.name)?.groupValues?.get(1)?.toIntOrNull()?.let { it to f } }.sortedBy { it.first }
        if(numbered.isEmpty())return emptyList()
        val max=numbered.last().first
        val byNumber=numbered.toMap()
        return (0..max).mapNotNull { n -> byNumber[n] }
    }
    fun close() { executor.shutdownNow(); login.values.forEach { it.disposeAll() } }
}