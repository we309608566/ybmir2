package com.ybmir2

import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Environment
import android.text.InputFilter
import android.text.InputType
import android.widget.EditText
import android.app.AlertDialog
import android.provider.Settings
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import org.json.JSONObject
import com.ybmir2.mobile.EbitenView
import com.ybmir2.mobile.Mobile
import java.io.File
import java.io.FileOutputStream

/**
 * Android host preflight and in-process MarfaGo server bootstrap.
 * The Ebitengine bootstrap view is attached after startup; game content stays
 * on its explicit bootstrap screen until verified resources and protocol scenes are ported.
 */
class MainActivity : Activity() {
    private val resourceRoot = File("/storage/emulated/0/mir2")
    private val configRoot by lazy { File(filesDir, "serverconfig") }
    private lateinit var status: TextView
    private var gameView: EbitenView? = null
    private val hostActionHandler = Handler(Looper.getMainLooper())
    private val hostActionPoll = object : Runnable {
        override fun run() {
            if (gameView != null && !isFinishing) {
                val action = Mobile.consumeHostAction()
                when {
                    action == "finish-activity" -> finish()
                    action == "edit-account" -> showCredentialDialog("account")
                    action == "edit-password" -> showCredentialDialog("password")
                    action.startsWith("edit-registration:") ->
                        showRegistrationFieldDialog(action.removePrefix("edit-registration:"))
                    action.startsWith("edit-change-password:") ->
                        showChangePasswordFieldDialog(action.removePrefix("edit-change-password:"))
                    action == "edit-character-name" -> showCharacterNameDialog()
                    action == "character-slots-full" -> showCharacterSlotsFullDialog()
                    action.startsWith("confirm-character-delete:") ->
                        showDeleteCharacterDialog(action.removePrefix("confirm-character-delete:"))
                }
                if (!isFinishing) hostActionHandler.postDelayed(this, 100L)
            }
        }
    }
    @Volatile private var startupStarted = false
    @Volatile private var serverStarted = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        showStatus("YBMir2 正在检查原版资源目录…")
        checkAccessAndResources()
    }

    override fun onResume() {
        super.onResume()
        gameView?.resumeGame()
        if (gameView != null) startHostActionPolling()
        if (::status.isInitialized && hasAllFilesAccess() && !startupStarted && !serverStarted) {
            checkResourceDirectories()
        }
    }

    override fun onPause() {
        hostActionHandler.removeCallbacks(hostActionPoll)
        gameView?.suspendGame()
        super.onPause()
    }

    override fun onDestroy() {
        hostActionHandler.removeCallbacks(hostActionPoll)
        if (serverStarted) {
            serverStarted = false
            Thread {
                val error = Mobile.stopLocalServer()
                if (error.isNotEmpty()) {
                    android.util.Log.e("YBMir2", "Embedded server shutdown failed: $error")
                }
            }.start()
        }
        super.onDestroy()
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
        val required = listOf("Data" to "data", "Map" to "map", "Wav" to "wav")
        val missing = required.filter { (upper, lower) ->
            !File(resourceRoot, upper).isDirectory && !File(resourceRoot, lower).isDirectory
        }.map { it.first }
        if (!resourceRoot.isDirectory || missing.isNotEmpty()) {
            val detail = if (!resourceRoot.isDirectory) {
                "找不到 ${resourceRoot.absolutePath}"
            } else {
                "缺少客户端资源目录（支持大小写）：${missing.joinToString(", ")}"
            }
            showStatus("原版资源检查未通过\n$detail")
            return
        }
        if (startupStarted || serverStarted) return
        startupStarted = true
        showStatus("原版资源检查通过\n正在准备 APK 内置 MarfaGo 服务端配置…")
        Thread {
            val preparationError = try {
                copyAssetTree("serverconfig", configRoot)
                if (!File(configRoot, "server.jsonc").isFile) {
                    "APK 内缺少 serverconfig/server.jsonc（请检查服务端配置打包步骤）"
                } else {
                    ""
                }
            } catch (e: Exception) {
                "释放 APK 内置服务端配置失败：${e.message}"
            }
            val error = if (preparationError.isEmpty()) {
                Mobile.startLocalServer(resourceRoot.absolutePath, configRoot.absolutePath)
            } else {
                preparationError
            }
            val connectError = if (error.isEmpty()) Mobile.connectLocalClient() else ""
            if (error.isEmpty() && connectError.isNotEmpty()) {
                Mobile.stopLocalClient()
                Mobile.stopLocalServer()
            }
            val resourceError = if (error.isEmpty() && connectError.isEmpty()) {
                try {
                    JSONObject(Mobile.loadLoginSceneResources(resourceRoot.absolutePath)).optString("error")
                } catch (e: Exception) {
                    "资源解析诊断返回无效数据：${e.message}"
                }
            } else {
                ""
            }
            if (resourceError.isNotEmpty()) {
                Mobile.stopLocalClient()
                Mobile.stopLocalServer()
            }
            runOnUiThread {
                startupStarted = false
                if (error.isNotEmpty()) {
                    showStatus("本地服务端启动失败\n$error")
                } else if (connectError.isNotEmpty()) {
                    showStatus("本地服务端已启动，但客户端连接失败\n$connectError")
                } else if (resourceError.isNotEmpty()) {
                    showStatus("原版登录素材加载失败\n$resourceError")
                } else {
                    serverStarted = true
                    try {
                        // Decoded Delphi WIL frames are attached before the game renderer starts.
                        Mobile.startGame()
                        val view = EbitenView(this).apply {
                            keepScreenOn = true
                        }
                        gameView = view
                        setContentView(view)
                        // Startup can finish after Activity.onResume; explicitly foreground this view.
                        view.resumeGame()
                        startHostActionPolling()
                    } catch (e: Exception) {
                        gameView = null
                        showStatus("Ebitengine 游戏视图初始化失败\n${e.message}")
                    }
                }
            }
        }.start()
    }

    private fun showCredentialDialog(field: String) {
        if (isFinishing) return
        val isPassword = field == "password"
        val input = EditText(this).apply {
            inputType = if (isPassword) {
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            } else {
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            }
            filters = arrayOf(InputFilter.LengthFilter(if (isPassword) 10 else 14))
            setSingleLine(true)
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle(if (isPassword) "输入密码" else "输入账号")
            .setView(input)
            .setNegativeButton("取消", null)
            .setPositiveButton("确定", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val value = input.text?.toString().orEmpty()
                if (value.isNotEmpty()) {
                    Mobile.setLoginField(field, value)
                    dialog.dismiss()
                } else {
                    input.error = "不能为空"
                }
            }
        }
        dialog.window?.setSoftInputMode(
            android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE
        )
        dialog.show()
        input.requestFocus()
    }

    private fun showRegistrationFieldDialog(field: String) {
        if (isFinishing) return
        val spec = when (field) {
            "account" -> Triple("注册账号", 10, false)
            "password" -> Triple("注册密码", 10, true)
            "confirm-password" -> Triple("确认密码", 10, true)
            "user-name" -> Triple("姓名", 20, false)
            "ss-no" -> Triple("身份证号", 18, false)
            "birthday" -> Triple("生日（年/月/日）", 10, false)
            "quiz-1" -> Triple("密保问题一", 20, false)
            "answer-1" -> Triple("密保答案一", 12, false)
            "quiz-2" -> Triple("密保问题二", 20, false)
            "answer-2" -> Triple("密保答案二", 12, false)
            "phone" -> Triple("电话号码", 14, false)
            "mobile-phone" -> Triple("移动电话号码", 13, false)
            "email" -> Triple("电子邮箱", 40, false)
            else -> return
        }
        val input = EditText(this).apply {
            inputType = if (spec.third) {
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            } else {
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            }
            filters = arrayOf(InputFilter.LengthFilter(spec.second))
            setSingleLine(true)
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle(spec.first)
            .setView(input)
            .setNegativeButton("取消", null)
            .setPositiveButton("确定", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val value = input.text?.toString().orEmpty()
                Mobile.setRegistrationField(field, value)
                dialog.dismiss()
            }
        }
        dialog.window?.setSoftInputMode(
            android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE
        )
        dialog.show()
        input.requestFocus()
    }

    private fun showChangePasswordFieldDialog(field: String) {
        if (isFinishing) return
        val spec = when (field) {
            "account" -> Triple("修改密码 - 账号", 10, false)
            "current-password" -> Triple("当前密码", 10, true)
            "new-password" -> Triple("新密码", 10, true)
            "confirm-password" -> Triple("确认新密码", 10, true)
            else -> return
        }
        val input = EditText(this).apply {
            inputType = if (spec.third) {
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            } else {
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            }
            filters = arrayOf(InputFilter.LengthFilter(spec.second))
            setSingleLine(true)
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle(spec.first)
            .setView(input)
            .setNegativeButton("取消", null)
            .setPositiveButton("确定", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                Mobile.setChangePasswordField(field, input.text?.toString().orEmpty())
                dialog.dismiss()
            }
        }
        dialog.window?.setSoftInputMode(
            android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE
        )
        dialog.show()
        input.requestFocus()
    }

    private fun showCharacterSlotsFullDialog() {
        if (isFinishing) return
        AlertDialog.Builder(this)
            .setMessage("最多只能创建两个角色")
            .setPositiveButton("确定", null)
            .show()
    }

    private fun showDeleteCharacterDialog(characterName: String) {
        if (isFinishing || characterName.isBlank()) return
        AlertDialog.Builder(this)
            .setTitle("删除角色")
            .setMessage("“$characterName”删除后无法恢复，一段时间内不能使用相同的角色名称。\n确定要删除这个角色吗？")
            .setNegativeButton("取消", null)
            .setPositiveButton("删除") { _, _ ->
                val error = Mobile.deleteCharacter(characterName)
                if (error.isNotEmpty()) {
                    Toast.makeText(this, error, Toast.LENGTH_LONG).show()
                }
            }
            .show()
    }

    private fun showCharacterNameDialog() {
        if (isFinishing) return
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            filters = arrayOf(InputFilter.LengthFilter(14)) // IntroScn.TSelectChrScene.Create: EdChrName.MaxLength
            setSingleLine(true)
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("创建角色")
            .setMessage("请输入角色名称")
            .setView(input)
            .setNegativeButton("取消", null)
            .setPositiveButton("确定", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val value = input.text?.toString().orEmpty().trim()
                if (value.isNotEmpty()) {
                    Mobile.setCharacterName(value)
                    dialog.dismiss()
                } else {
                    input.error = "不能为空"
                }
            }
        }
        dialog.window?.setSoftInputMode(
            android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE
        )
        dialog.show()
        input.requestFocus()
    }

    private fun startHostActionPolling() {
        hostActionHandler.removeCallbacks(hostActionPoll)
        hostActionHandler.post(hostActionPoll)
    }

    private fun copyAssetTree(assetPath: String, target: File) {
        val children = assets.list(assetPath) ?: emptyArray()
        if (children.isNotEmpty()) {
            if (!target.exists() && !target.mkdirs()) {
                throw IllegalStateException("无法创建目录：${target.absolutePath}")
            }
            for (child in children) {
                copyAssetTree("$assetPath/$child", File(target, child))
            }
            return
        }
        target.parentFile?.let {
            if (!it.exists() && !it.mkdirs()) {
                throw IllegalStateException("无法创建目录：${it.absolutePath}")
            }
        }
        assets.open(assetPath).use { input ->
            FileOutputStream(target).use { output -> input.copyTo(output) }
        }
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
