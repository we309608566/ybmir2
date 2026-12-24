package com.ybmir2

import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.os.Environment
import android.text.InputFilter
import android.text.InputType
import android.text.Editable
import android.text.TextWatcher
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.content.Context
import android.widget.EditText
import android.widget.FrameLayout
import android.view.ViewGroup
import kotlin.math.min
import kotlin.math.roundToInt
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
    private var gameRoot: FrameLayout? = null
    private var activeSourceEdit: EditText? = null
    private val hostActionHandler = Handler(Looper.getMainLooper())
    private val hostActionPoll = object : Runnable {
        override fun run() {
            if (gameView != null && !isFinishing) {
                val action = Mobile.consumeHostAction()
                when {
                    action == "finish-activity" -> finish()
                    action.startsWith("edit-field:") -> showSourceEditField(action)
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
                        val root = FrameLayout(this).apply {
                            addView(view, FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            ))
                        }
                        gameView = view
                        gameRoot = root
                        setContentView(root)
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

    // The native EditText is a transparent 1x1 IME bridge placed at the
    // exact Delphi TEdit origin. All visible field art and text remain drawn
    // by the original WIL scene; no Android dialog or replacement control is shown.
    private fun showSourceEditField(action: String) {
        if (isFinishing) return
        val parts = action.split(":")
        if (parts.size != 10) return
        val scope = parts[1]
        val field = parts[2]
        val left = parts[3].toIntOrNull() ?: return
        val top = parts[4].toIntOrNull() ?: return
        val width = parts[5].toIntOrNull() ?: return
        val height = parts[6].toIntOrNull() ?: return
        val maxLength = parts[7].toIntOrNull() ?: return
        val password = parts[8] == "1"
        val initial = try {
            String(android.util.Base64.decode(parts[9], android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP))
        } catch (_: IllegalArgumentException) { "" }
        val root = gameRoot ?: return
        root.post {
            if (isFinishing || root.width <= 0 || root.height <= 0) return@post
            activeSourceEdit?.let { root.removeView(it) }
            val scale = min(root.width / 800f, root.height / 600f)
            if (scale <= 0f) return@post
            val offsetX = (root.width - 800f * scale) / 2f
            val offsetY = (root.height - 600f * scale) / 2f
            val x = (offsetX + left * scale).roundToInt()
            val y = (offsetY + top * scale).roundToInt()
            val edit = EditText(this).apply {
                alpha = 0.01f
                setTextColor(Color.TRANSPARENT)
                setBackgroundColor(Color.TRANSPARENT)
                setTextSize(1f)
                includeFontPadding = false
                isCursorVisible = false
                isFocusable = true
                isFocusableInTouchMode = true
                inputType = if (password) {
                    InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                } else {
                    InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                }
                imeOptions = EditorInfo.IME_ACTION_DONE
                filters = arrayOf(InputFilter.LengthFilter(maxLength))
                setSingleLine(true)
                setText(initial)
            }
            val params = FrameLayout.LayoutParams(1, 1).apply {
                leftMargin = x
                topMargin = y
            }
            root.addView(edit, params)
            activeSourceEdit = edit
            edit.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    Mobile.setSourceEditField(scope, field, s?.toString().orEmpty())
                }
                override fun afterTextChanged(s: Editable?) {}
            })
            edit.setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_DONE) {
                    Mobile.setSourceEditField(scope, field, edit.text?.toString().orEmpty())
                    val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                    imm.hideSoftInputFromWindow(edit.windowToken, 0)
                    root.removeView(edit)
                    activeSourceEdit = null
                    true
                } else false
            }
            window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING)
            edit.requestFocus()
            edit.post {
                val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                imm.showSoftInput(edit, InputMethodManager.SHOW_IMPLICIT)
            }
        }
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
