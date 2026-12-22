package com.ybmir2

import android.os.Bundle
import android.util.Log
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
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
                    "encodeWindowsAnsi" -> {
                        val text = call.argument<String>("text").orEmpty()
                        val codePage = call.argument<String>("codePage") ?: "GBK"
                        try {
                            val encoded = Charset.forName(codePage).newEncoder()
                                .onMalformedInput(CodingErrorAction.REPORT)
                                .onUnmappableCharacter(CodingErrorAction.REPORT)
                                .encode(CharBuffer.wrap(text))
                            val bytes = ByteArray(encoded.remaining())
                            encoded.get(bytes)
                            result.success(bytes)
                        } catch (error: Exception) {
                            result.error("ANSI_CODEC_ERROR", error.message, null)
                        }
                    }
                    "decodeWindowsAnsi" -> {
                        val bytes = call.argument<ByteArray>("bytes") ?: ByteArray(0)
                        val codePage = call.argument<String>("codePage") ?: "GBK"
                        try {
                            val decoded = Charset.forName(codePage).newDecoder()
                                .onMalformedInput(CodingErrorAction.REPORT)
                                .onUnmappableCharacter(CodingErrorAction.REPORT)
                                .decode(ByteBuffer.wrap(bytes))
                                .toString()
                            result.success(decoded)
                        } catch (error: Exception) {
                            result.error("ANSI_CODEC_ERROR", error.message, null)
                        }
                    }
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
