package com.mir2.android

import android.app.Activity
import android.content.Intent
import android.os.Bundle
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
                val intent = Intent(this@MainActivity, ServerHostService::class.java)
                startForegroundService(intent)
                serviceStatus.text = "服务状态：启动请求已提交（查看 Mir2Server 日志）"
                Log.i(CLIENT_TAG, "server host start requested")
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

        // M0 acceptance: starting the client screen also starts the local server host.
        startForegroundService(Intent(this, ServerHostService::class.java))
        serviceStatus.text = "服务状态：启动请求已提交（查看 Mir2Server 日志）"
        Log.i(CLIENT_TAG, "server host auto-start requested")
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
    }
}
