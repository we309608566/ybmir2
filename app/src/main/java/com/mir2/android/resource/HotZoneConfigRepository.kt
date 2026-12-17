package com.mir2.android.resource

import android.os.FileObserver
import android.util.Log
import com.mir2.core.scene.HotZone
import com.mir2.core.scene.HotZoneTable
import java.io.File
import java.util.concurrent.Executor
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Hotzone precedence: server JSON > /sdcard/mir2/ui/hotzone.json > built-in table.
 * Each successful reload swaps the complete table; malformed input leaves last-good data intact.
 */
class HotZoneConfigRepository(
    private val table: HotZoneTable,
    private val builtIn: List<HotZone>,
    private val serverJson: () -> String? = { null },
    private val file: File = File("/sdcard/mir2/ui/hotzone.json"),
    executor: Executor? = null
) : AutoCloseable {
    private val ownsExecutor = executor == null
    private val reloadExecutor: Executor = executor ?: Executors.newSingleThreadExecutor { task ->
        Thread(task, "Mir2HotZoneReload").apply { isDaemon = true }
    }
    private val closed = AtomicBoolean(false)
    @Volatile private var observer: FileObserver? = null

    @Synchronized
    fun startWatching() {
        check(!closed.get()) { "hotzone repository is closed" }
        observer?.stopWatching()
        reload()
        val parent = file.parentFile ?: return
        observer = object : FileObserver(
            parent.absolutePath,
            FileObserver.CLOSE_WRITE or FileObserver.MOVED_TO or FileObserver.CREATE or FileObserver.DELETE
        ) {
            override fun onEvent(event: Int, path: String?) {
                if (path == file.name || path == null) reload()
            }
        }.also { it.startWatching() }
    }

    fun onServerConfigurationChanged() = reload()

    fun reload() {
        if (closed.get()) return
        try {
            reloadExecutor.execute {
                if (closed.get()) return@execute
                try {
                    val remote = serverJson()
                    val (selected, source) = when {
                        !remote.isNullOrBlank() ->
                            HotZoneJsonCodec.parse(remote) to "server"
                        file.isFile ->
                            HotZoneJsonCodec.parse(file.readText(Charsets.UTF_8)) to "file"
                        else -> builtIn.toList() to "builtin"
                    }
                    if (closed.get()) return@execute
                    table.replace(selected)
                    Log.i(TAG, "HOTZONE_TABLE_REPLACED count=${selected.size} source=$source")
                } catch (error: Exception) {
                    if (!closed.get()) {
                        Log.e(TAG, "HOTZONE_RELOAD_FAILED; retaining last valid table", error)
                    }
                }
            }
        } catch (error: RejectedExecutionException) {
            if (!closed.get()) Log.e(TAG, "HOTZONE_RELOAD_REJECTED", error)
        }
    }

    @Synchronized
    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        observer?.stopWatching()
        observer = null
        if (ownsExecutor) (reloadExecutor as ExecutorService).shutdown()
    }

    companion object { private const val TAG = "Mir2HotZone" }
}
