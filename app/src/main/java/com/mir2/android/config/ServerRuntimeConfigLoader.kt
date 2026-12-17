package com.mir2.android.config

import android.util.Log
import com.mir2.core.config.PacketSessionConfig
import org.json.JSONObject
import java.io.File

/**
 * Loads the single runtime configuration from the user-managed Mir2 directory.
 * No protocol limits are silently defaulted: all packet-session values are required.
 */
class ServerRuntimeConfigLoader(
    private val configFile: File = File("/sdcard/mir2/app.json")
) {
    fun load(): PacketSessionConfig {
        require(configFile.isFile) {
            "Missing ${configFile.absolutePath}; create app.json with required packetSession settings"
        }
        val root = JSONObject(configFile.readText(Charsets.UTF_8))
        val packet = root.getJSONObject("packetSession")
        return PacketSessionConfig(
            maxSessions = packet.getInt("maxSessions"),
            maxPacketLength = packet.getInt("maxPacketLength"),
            outboundQueueCapacity = packet.getInt("outboundQueueCapacity"),
            inboundRateCapacity = packet.getDouble("inboundRateCapacity"),
            inboundRateRefillPerSecond = packet.getDouble("inboundRateRefillPerSecond")
        )
    }

    companion object {
        private const val TAG = "Mir2Config"
    }
}
