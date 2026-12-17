package com.mir2.res

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.nio.charset.Charset

data class MapInfoEntry(val id: Int, val name: String, val safeZone: Boolean, val mapFile: File, val backdropName: String? = null)

object MapInfoReader {
    fun read(mapDirectory: File): List<MapInfoEntry> {
        val infoFile = mapDirectory.listFiles()?.firstOrNull {
            it.isFile && it.name.equals("MapInfo.txt", ignoreCase = true)
        } ?: File(mapDirectory, "MapInfo.txt")
        require(infoFile.isFile) { "MapInfo.txt missing: ${infoFile.absolutePath}" }
        val text = decodeText(infoFile)
        return text.lineSequence().mapIndexedNotNull { lineIndex, raw ->
            val line = raw.substringBefore('#').trim()
            if (line.isEmpty()) return@mapIndexedNotNull null
            val parts = line.split(Regex("\\s+"), limit = 4)
            require(parts.size >= 2) { "Invalid MapInfo line=${lineIndex + 1} file=${infoFile.name}: $raw" }
            val id = parts[0].toIntOrNull()
                ?: throw IllegalArgumentException("Invalid map id line=${lineIndex + 1} file=${infoFile.name}")
            val name = parts[1]
            val safe = parts.getOrNull(2)?.let { it == "1" || it.equals("true", true) } ?: false
            val mapFile = mapDirectory.listFiles()?.firstOrNull {
                it.isFile && it.name.equals("$id.map", ignoreCase = true)
            } ?: File(mapDirectory, "$id.map")
            MapInfoEntry(id, name, safe, mapFile, parts.getOrNull(3)?.takeIf { it.isNotBlank() })
        }.toList()
    }

    private fun decodeText(file: File): String {
        val bytes = file.readBytes()
        return try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: Throwable) {
            Charset.forName("GBK").decode(ByteBuffer.wrap(bytes)).toString()
        }
    }
}

data class MapHeader(val width: Int, val height: Int, val raw: ByteArray)

object MapHeaderReader {
    const val HEADER_BYTES = 52

    fun read(file: File): MapHeader {
        require(file.isFile) { "Map file missing: ${file.absolutePath}" }
        RandomAccessFile(file, "r").use { raf ->
            require(raf.length() >= HEADER_BYTES) { "Map header truncated: ${file.name}" }
            val raw = ByteArray(HEADER_BYTES)
            raf.readFully(raw)
            val width = (raw[0].toInt() and 0xff) or ((raw[1].toInt() and 0xff) shl 8)
            val height = (raw[2].toInt() and 0xff) or ((raw[3].toInt() and 0xff) shl 8)
            require(width in 1..4096 && height in 1..4096) {
                "Invalid map header dimensions ${width}x$height file=${file.name}"
            }
            return MapHeader(width, height, raw)
        }
    }
}
