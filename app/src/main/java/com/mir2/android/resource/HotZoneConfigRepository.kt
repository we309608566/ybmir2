package com.mir2.android.resource

import android.os.FileObserver
import android.util.Log
import com.mir2.core.scene.HotZone
import com.mir2.core.scene.HotZoneTable
import java.io.File
import java.util.concurrent.Executor
import java.util.concurrent.Executors

/**
 * Hotzone precedence: server JSON > /sdcard/mir2/ui/hotzone.json > built-in table.
 * Each successful reload swaps the complete table; malformed input leaves last-good data intact.
 */
class HotZoneConfigRepository(
    private val table: HotZoneTable,
    private val builtIn: List<HotZone>,
    private val serverJson: () -> String? = { null },
    private val file: File = File("/sdcard/mir2/ui/hotzone.json"),
    private val executor: Executor = Executors.newSingleThreadExecutor()
) : AutoCloseable {
    @Volatile private var observer: FileObserver? = null

    fun startWatching() {
        reload()
        val parent = file.parentFile ?: return
        observer = object : FileObserver(parent.absolutePath, FileObserver.CLOSE_WRITE or FileObserver.MOVED_TO or FileObserver.CREATE or FileObserver.DELETE) {
            override fun onEvent(event: Int, path: String?) {
                if (path == file.name || path == null) reload()
            }
        }.also { it.startWatching() }
    }

    fun onServerConfigurationChanged() = reload()

    fun reload() {
        executor.execute {
            try {
                val remote = serverJson()
                val selected = when {
                    !remote.isNullOrBlank() -> HotZoneJsonCodec.parse(remote)
                    file.isFile -> HotZoneJsonCodec.parse(file.readText(Charsets.UTF_8))
                    else -> builtIn
                }
                table.replace(selected)
                Log.i(TAG, "HOTZONE_TABLE_REPLACED count=${selected.size} source=${
                    when {
                        !remote.isNullOrBlank() -> "server"
                        file.isFile -> "file"
                        else -> "builtin"
                    }
                }")
            } catch (error: Exception) {
                Log.e(TAG, "HOTZONE_RELOAD_FAILED; retaining last valid table", error)
            }
        }
    }

    override fun close() {
        observer?.stopWatching()
        observer = null
    }

    companion object { private const val TAG = "Mir2HotZone" }
}
