package com.ybmir2

import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import java.io.File

/**
 * Android host preflight for the user-provided ten-anniversary resource tree.
 * The generated EbitenView is attached only after permission and directory
 * checks have succeeded; no resource is copied into the APK.
 */
class MainActivity : Activity() {
    private val resourceRoot = File("/storage/emulated/0/mir2")
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        showStatus("YBMir2 正在检查原版资源目录…")
        checkAccessAndResources()
    }

    override fun onResume() {
        super.onResume()
        if (::status.isInitialized && hasAllFilesAccess()) {
            checkResourceDirectories()
        }
    }

    private fun hasAllFilesAccess(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.R || Environment.isExternalStorageManager()

    private fun checkAccessAndResources() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !hasAllFilesAccess()) {
            showStatus("需要访问手机 /mir2 原版资源目录。请在系统页面允许 YBMir2 管理所有文件。")
            try {
                val intent = Intent(
                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:$packageName")
                )
                startActivity(intent)
            } catch (_: Exception) {
                startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
            }
            return
        }
        checkResourceDirectories()
    }

    private fun checkResourceDirectories() {
        val required = listOf("data", "map", "wav", "server")
        val missing = required.filter { !File(resourceRoot, it).isDirectory }
        if (!resourceRoot.isDirectory || missing.isNotEmpty()) {
            val detail = if (!resourceRoot.isDirectory) {
                "找不到 ${resourceRoot.absolutePath}"
            } else {
                "缺少目录：" + missing.joinToString(", ")
            }
            showStatus("原版资源检查未通过\n$detail\n请检查目录名称及大小写。")
            return
        }
        showStatus("原版资源目录检查通过\n${resourceRoot.absolutePath}\n正在准备游戏客户端…")
        // The Go server startup and generated Ebitengine EbitenView attachment
        // are wired here after the server package is extracted into an
        // embeddable library. Do not launch a client without its local server.
    }

    private fun showStatus(message: String) {
        status = TextView(this).apply {
            text = message
            textSize = 18f
            gravity = Gravity.CENTER
            setPadding(32, 24, 32, 24)
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            addView(status)
        })
    }
}
