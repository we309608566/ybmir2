package com.mir2.shared

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream

data class CharacterSummary(val name: String, val job: String, val level: Int, val gender: String = "男")
data class CharacterList(val characters: List<CharacterSummary>, val selectedIndex: Int) {
    val selected: CharacterSummary? get() = characters.getOrNull(selectedIndex)
}

/** Shared account character-list payload: count, selected index, then UTF-8 name/job/level/gender fields. */
object CharacterListCodec {
    fun encode(characters: List<CharacterSummary>, selectedIndex: Int): ByteArray {
        require(characters.size <= 3) { "At most three character slots are supported" }
        require(selectedIndex == -1 || selectedIndex in characters.indices)
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { out ->
            out.writeShort(characters.size)
            out.writeShort(if (selectedIndex < 0) 0xffff else selectedIndex)
            characters.forEach { character ->
                writeString(out, character.name)
                writeString(out, character.job)
                writeString(out, character.level.toString())
                writeString(out, character.gender)
            }
        }
        return bytes.toByteArray()
    }

    fun decode(payload: ByteArray): CharacterList {
        DataInputStream(ByteArrayInputStream(payload)).use { input ->
            val count = input.readUnsignedShort()
            val selectedWire = input.readUnsignedShort()
            require(count <= 3) { "Character list exceeds account limit: $count" }
            val characters = ArrayList<CharacterSummary>(count)
            repeat(count) {
                characters += CharacterSummary(readString(input), readString(input), readString(input).toInt(), readString(input))
            }
            require(input.available() == 0) { "Trailing bytes in character-list payload" }
            val selectedIndex = if (selectedWire == 0xffff) -1 else selectedWire
            require(selectedIndex == -1 || selectedIndex in characters.indices) {
                "Selected character index out of range: $selectedIndex"
            }
            return CharacterList(characters, selectedIndex)
        }
    }

    private fun writeString(out: DataOutputStream, value: String) {
        val bytes = value.toByteArray(Charsets.UTF_8)
        require(bytes.size <= 0xffff)
        out.writeShort(bytes.size)
        out.write(bytes)
    }

    private fun readString(input: DataInputStream): String {
        val length = input.readUnsignedShort()
        val bytes = ByteArray(length)
        input.readFully(bytes)
        return bytes.toString(Charsets.UTF_8)
    }
}
