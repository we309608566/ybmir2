package com.mir2.android.config

import com.mir2.core.config.DatabaseRuntimeConfig
import com.mir2.core.config.PacketSessionConfig
import com.mir2.core.config.ServerRuntimeConfig
import org.json.JSONObject
import java.io.File

/**
 * Loads all runtime limits consumed by the host from one user-managed app.json.
 * No protocol, traffic, or database capacity values are silently defaulted.
 */
class ServerRuntimeConfigLoader(
    private val configFile: File = File("/sdcard/mir2/app.json")
) {
    fun load(): ServerRuntimeConfig {
        require(configFile.isFile) {
            "Missing ${configFile.absolutePath}; create app.json with required packetSession and database settings"
        }
        val root = JSONObject(configFile.readText(Charsets.UTF_8))
        val packet = root.getJSONObject("packetSession")
        val database = root.getJSONObject("database")
        return ServerRuntimeConfig(
            packetSession = PacketSessionConfig(
                maxSessions = packet.requiredInt("packetSession", "maxSessions"),
                maxPacketLength = packet.requiredInt("packetSession", "maxPacketLength"),
                outboundQueueCapacity = packet.requiredInt("packetSession", "outboundQueueCapacity"),
                inboundRateCapacity = packet.requiredDouble("packetSession", "inboundRateCapacity"),
                inboundRateRefillPerSecond = packet.requiredDouble("packetSession", "inboundRateRefillPerSecond")
            ),
            database = DatabaseRuntimeConfig(
                writerQueueCapacity = database.requiredInt("database", "writerQueueCapacity")
            )
        )
    }

    private fun JSONObject.requiredInt(section: String, name: String): Int {
        val value = get(name)
        require(value is Number) { "$section.$name must be a JSON number" }
        val number = value.toDouble()
        require(number.isFinite() && number % 1.0 == 0.0 &&
            number >= Int.MIN_VALUE.toDouble() && number <= Int.MAX_VALUE.toDouble()
        ) { "$section.$name must be an integer in range" }
        return number.toInt()
    }

    private fun JSONObject.requiredDouble(section: String, name: String): Double {
        val value = get(name)
        require(value is Number) { "$section.$name must be a JSON number" }
        return value.toDouble().also {
            require(it.isFinite()) { "$section.$name must be finite" }
        }
    }
}
