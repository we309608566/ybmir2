package com.ybmir2

import android.os.Bundle
import android.util.Log
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel

class MainActivity : FlutterActivity() {
    private var nativeChannel: MethodChannel? = null

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        nativeChannel = MethodChannel(flutterEngine.dartExecutor.binaryMessenger, CHANNEL).also { channel ->
            channel.setMethodCallHandler { call, result ->
                when (call.method) {
                    "hostPing" -> result.success(mapOf("platform" to "android", "transport" to "flutter-method-channel"))
                    "writeLog" -> {
                        val line = call.argument<String>("line").orEmpty()
                        Log.d("ybmir2", line)
                        result.success(true)
                    }
                    else -> result.notImplemented()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        nativeChannel?.invokeMethod("hostLifecycle", mapOf("state" to "resumed"))
    }

    override fun onPause() {
        nativeChannel?.invokeMethod("hostLifecycle", mapOf("state" to "paused"))
        super.onPause()
    }

    companion object {
        private const val CHANNEL = "ybmir2/native"
    }
}
