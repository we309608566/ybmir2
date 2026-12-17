package com.mir2.android

import android.app.Activity
import android.Manifest
import android.content.pm.PackageManager
import android.content.Intent
import android.os.Bundle
import android.os.Environment
import android.net.Uri
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.mir2.android.server.core.ServerHostService
import com.mir2.core.EngineIdentity

class MainActivity : Activity() {
    private lateinit var serviceStatus: TextView
    private var pendingHostStart = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Log.i(CLIENT_TAG, "M0 settings screen created version=${EngineIdentity.VERSION_NAME}")

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(20))
        }

        val scroll = ScrollView(this).apply {
            addView(content)
        }

        content.addView(TextView(this).apply {
            text = "Mir2 Android · M0"
            textSize = 24f
        }, matchWidth())

        content.addView(TextView(this).apply {
            text = "客户端设置"
            textSize = 18f
            setPadding(0, dp(16), 0, dp(8))
        }, matchWidth())

        content.addView(label("服务器地址"))
        content.addView(EditText(this).apply {
            setText("127.0.0.1")
            setSingleLine(true)
            hint = "127.0.0.1"
        }, matchWidth())

        content.addView(label("登录端口"))
        content.addView(EditText(this).apply {
            setText("7000")
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            setSingleLine(true)
        }, matchWidth())

        content.addView(label("素材目录（只读）"))
        content.addView(EditText(this).apply {
            setText("/sdcard/mir2")
            isFocusable = false
            isClickable = false
        }, matchWidth())

        content.addView(TextView(this).apply {
            text = "构建阶段：M0 框架骨架。资源检查和连接功能将在后续阶段接入。"
            textSize = 13f
            setPadding(0, dp(12), 0, dp(12))
        }, matchWidth())

        serviceStatus = TextView(this).apply {
            text = "服务状态：尚未启动"
            textSize = 15f
            setPadding(0, dp(12), 0, dp(12))
        }
        content.addView(serviceStatus, matchWidth())

        content.addView(Button(this).apply {
            text = "启动六服务骨架"
            setOnClickListener {
                requestStorageThenStartHost()
            }
        }, matchWidth())

        content.addView(Button(this).apply {
            text = "停止服务骨架"
            setOnClickListener {
                stopService(Intent(this@MainActivity, ServerHostService::class.java))
                serviceStatus.text = "服务状态：已发送停止请求"
                Log.i(CLIENT_TAG, "server host stop requested")
            }
        }, matchWidth())

        content.addView(TextView(this).apply {
            text = "说明：本轮六个服务仅注册生命周期并报告 SKELETON_READY，不代表登录、网络或游戏业务已经实现。"
            textSize = 12f
            setPadding(0, dp(16), 0, 0)
        }, matchWidth())

        setContentView(scroll)

        requestStorageThenStartHost()
    }

    private fun requestStorageThenStartHost() {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.R &&
            checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingHostStart = true
            requestPermissions(arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE), REQUEST_READ_STORAGE)
            return
        }
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R && !Environment.isExternalStorageManager()) {
            pendingHostStart = true
            serviceStatus.text = "服务状态：请授权访问 /sdcard/mir2"
            val settingsIntent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + packageName))
            try {
                startActivityForResult(settingsIntent, REQUEST_STORAGE_ACCESS)
            } catch (error: Exception) {
                pendingHostStart = false
                serviceStatus.text = "服务状态：无法打开存储授权设置"
                Log.e(CLIENT_TAG, "storage settings unavailable", error)
            }
            return
        }
        startHostService()
    }

    private fun startHostService() {
        pendingHostStart = false
        try {
            startForegroundService(Intent(this, ServerHostService::class.java))
            serviceStatus.text = "服务状态：启动请求已提交（检查 app.json 与 Mir2Server 日志）"
            Log.i(CLIENT_TAG, "server host start requested")
        } catch (error: Exception) {
            serviceStatus.text = "服务状态：启动失败，请查看日志"
            Log.e(CLIENT_TAG, "server host start failed", error)
        }
    }

    @Deprecated("Deprecated in Android API; retained for compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_STORAGE_ACCESS && pendingHostStart) {
            if (Environment.isExternalStorageManager()) startHostService()
            else { pendingHostStart = false; serviceStatus.text = "服务状态：未授权，无法读取 app.json" }
        }
    }
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_READ_STORAGE && pendingHostStart) {
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
                startHostService()
            } else {
                pendingHostStart = false
                serviceStatus.text = "服务状态：未授权，无法读取 /sdcard/mir2/app.json"
            }
        }
    }

    private fun label(value: String) = TextView(this).apply {
        text = value
        textSize = 14f
        setPadding(0, dp(8), 0, dp(4))
    }

    private fun matchWidth() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.WRAP_CONTENT
    )

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val CLIENT_TAG = "Mir2Client"
        private const val REQUEST_STORAGE_ACCESS = 7102
        private const val REQUEST_READ_STORAGE = 7103
    }
}
