package com.mir2.android.config

import com.mir2.core.config.PacketSessionConfig
import org.json.JSONObject
import java.io.File

/**
 * Loads packet transport limits from the single user-managed runtime configuration.
 * No protocol or traffic values are silently defaulted.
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
            maxSessions = packet.requiredInt("maxSessions"),
            maxPacketLength = packet.requiredInt("maxPacketLength"),
            outboundQueueCapacity = packet.requiredInt("outboundQueueCapacity"),
            inboundRateCapacity = packet.requiredDouble("inboundRateCapacity"),
            inboundRateRefillPerSecond = packet.requiredDouble("inboundRateRefillPerSecond")
        )
    }

    private fun JSONObject.requiredInt(name: String): Int {
        val value = get(name)
        require(value is Number) { "packetSession.$name must be a JSON number" }
        val number = value.toDouble()
        require(number.isFinite() && number % 1.0 == 0.0 &&
            number >= Int.MIN_VALUE.toDouble() && number <= Int.MAX_VALUE.toDouble()
        ) { "packetSession.$name must be an integer in range" }
        return number.toInt()
    }

    private fun JSONObject.requiredDouble(name: String): Double {
        val value = get(name)
        require(value is Number) { "packetSession.$name must be a JSON number" }
        return value.toDouble().also {
            require(it.isFinite()) { "packetSession.$name must be finite" }
        }
    }
}
