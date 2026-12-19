package com.ybmir2.console

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.content.pm.ActivityInfo
import android.view.WindowManager
import android.webkit.WebSettings
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.documentfile.provider.DocumentFile
import androidx.webkit.WebViewAssetLoader
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : ComponentActivity() {
    private lateinit var webView: WebView
    private lateinit var assetLoader: WebViewAssetLoader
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

        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = (
            android.view.View.SYSTEM_UI_FLAG_FULLSCREEN
                or android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                or android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        )

        assetLoader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()

        webView = WebView(this)
        setContentView(webView)

        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true
        webView.settings.allowFileAccess = false
        webView.settings.allowContentAccess = true
        webView.settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
        webView.webChromeClient = WebChromeClient()
        webView.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView,
                request: android.webkit.WebResourceRequest
            ): android.webkit.WebResourceResponse? {
                return assetLoader.shouldInterceptRequest(request.url)
            }
        }
        webView.addJavascriptInterface(AndroidBridge(), "AndroidBridge")
        webView.loadUrl("https://appassets.androidplatform.net/assets/game/index.html")
    }

    private fun handleGrantedDirectory(uri: Uri, purpose: String) {
        try {
            // 保留系统授予的读取权限，应用重启后仍可尝试恢复该目录。
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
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
        fun getServerHttpBaseUrl(): String = "http://127.0.0.1:8080"

        @JavascriptInterface
        fun getServerWsUrl(): String = "ws://127.0.0.1:8080/ws"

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
