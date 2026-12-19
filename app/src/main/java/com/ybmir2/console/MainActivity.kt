package com.ybmir2.console

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.documentfile.provider.DocumentFile
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : ComponentActivity() {
    private lateinit var webView: WebView
    private var pendingPurpose: String = "client"
    private val preferences by lazy { getSharedPreferences("mir2_directory_permissions", MODE_PRIVATE) }

    private val directoryPicker = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri == null) {
            sendResult(JSONObject()
                .put("success", false)
                .put("purpose", pendingPurpose)
                .put("label", labelFor(pendingPurpose))
                .put("message", "用户取消了目录选择"))
            return@registerForActivityResult
        }
        handleGrantedDirectory(uri, pendingPurpose)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        webView = WebView(this)
        setContentView(webView)

        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true
        webView.settings.allowFileAccess = true
        webView.settings.allowContentAccess = true
        webView.webChromeClient = WebChromeClient()
        webView.webViewClient = WebViewClient()
        webView.addJavascriptInterface(AndroidBridge(), "AndroidBridge")
        webView.loadUrl("file:///android_asset/index.html")
    }

    private fun handleGrantedDirectory(uri: Uri, purpose: String) {
        try {
            // 保留系统授予的读取权限，应用重启后仍可尝试恢复该目录。
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
            contentResolver.takePersistableUriPermission(uri, flags)

            val tree = DocumentFile.fromTreeUri(this, uri)
                ?: throw IllegalStateException("系统返回的目录无法打开")
            val children = tree.listFiles()
            val names = JSONArray()
            children.forEach { names.put(it.name ?: "") }

            val displayName = tree.name ?: if (purpose == "client") "mir2" else "mirserver"
            val entry = JSONObject()
                .put("uri", uri.toString())
                .put("displayName", displayName)
                .put("childCount", children.size)
                .put("children", names)

            preferences.edit().putString(purpose, entry.toString()).apply()

            sendResult(JSONObject()
                .put("success", true)
                .put("purpose", purpose)
                .put("label", labelFor(purpose))
                .put("displayName", displayName)
                .put("childCount", children.size)
                .put("children", names))
        } catch (error: Exception) {
            sendResult(JSONObject()
                .put("success", false)
                .put("purpose", purpose)
                .put("label", labelFor(purpose))
                .put("message", error.message ?: "读取目录授权失败"))
        }
    }

    private fun sendResult(result: JSONObject) {
        runOnUiThread {
            val safeJson = JSONObject.quote(result.toString())
            webView.evaluateJavascript(
                "window.onNativeDirectoryResult && window.onNativeDirectoryResult(JSON.parse($safeJson));",
                null
            )
        }
    }

    private fun labelFor(purpose: String): String =
        if (purpose == "client") "客户端目录" else "服务端目录"

    inner class AndroidBridge {
        @JavascriptInterface
        fun chooseDirectory(purpose: String) {
            val safePurpose = if (purpose == "server") "server" else "client"
            runOnUiThread {
                pendingPurpose = safePurpose
                directoryPicker.launch(null)
            }
        }

        @JavascriptInterface
        fun getSavedDirectories(): String {
            val result = JSONObject()
            listOf("client", "server").forEach { key ->
                val raw = preferences.getString(key, null) ?: return@forEach
                try {
                    val saved = JSONObject(raw)
                    val uri = Uri.parse(saved.optString("uri"))
                    val stillReadable = DocumentFile.fromTreeUri(this@MainActivity, uri)?.exists() == true
                    if (stillReadable) {
                        result.put(key, saved)
                    } else {
                        preferences.edit().remove(key).apply()
                    }
                } catch (_: Exception) {
                    preferences.edit().remove(key).apply()
                }
            }
            return result.toString()
        }

        @JavascriptInterface
        fun clearSavedDirectories() {
            runOnUiThread {
                listOf("client", "server").forEach { key ->
                    val raw = preferences.getString(key, null)
                    if (raw != null) {
                        try {
                            val uri = Uri.parse(JSONObject(raw).optString("uri"))
                            contentResolver.releasePersistableUriPermission(
                                uri,
                                Intent.FLAG_GRANT_READ_URI_PERMISSION
                            )
                        } catch (_: Exception) {
                            // 即使系统权限已失效，也继续清理应用内记录。
                        }
                    }
                }
                preferences.edit().clear().apply()
            }
        }
    }

    override fun onDestroy() {
        webView.removeJavascriptInterface("AndroidBridge")
        webView.destroy()
        super.onDestroy()
    }
}
