package com.mir2.net

import android.content.Context

data class ServerEndpoint(val host: String, val port: Int)

object ServerConfig {
    private const val PREFS = "mir2_network"
    private const val KEY_HOST = "host"
    private const val KEY_PORT = "port"

    fun load(context: Context): ServerEndpoint {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return ServerEndpoint(prefs.getString(KEY_HOST, "10.0.2.2") ?: "10.0.2.2", prefs.getInt(KEY_PORT, 7100))
    }

    fun save(context: Context, host: String, port: Int) {
        require(host.isNotBlank()) { "Server host cannot be empty" }
        require(port in 1..65535) { "Invalid server port: $port" }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_HOST, host.trim())
            .putInt(KEY_PORT, port)
            .apply()
    }
}
