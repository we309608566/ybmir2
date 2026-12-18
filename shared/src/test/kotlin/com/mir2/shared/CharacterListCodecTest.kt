package com.mir2.shared

import org.junit.Assert.assertEquals
import org.junit.Test

class CharacterListCodecTest {
    @Test
    fun roundTripsSelectedCharacterAndThreeSlots() {
        val list = listOf(
            CharacterSummary("战士甲", "战士", 1, "男"),
            CharacterSummary("法师乙", "法师", 8, "女"),
            CharacterSummary("道士丙", "道士", 12, "男")
        )
        val decoded = CharacterListCodec.decode(CharacterListCodec.encode(list, 1))
        assertEquals(list, decoded.characters)
        assertEquals(1, decoded.selectedIndex)
        assertEquals("法师乙", decoded.selected?.name)
        assertEquals("女", decoded.selected?.gender)
    }

    @Test
    fun roundTripsEmptyCharacterSlots() {
        val decoded = CharacterListCodec.decode(CharacterListCodec.encode(emptyList(), -1))
        assertEquals(emptyList<CharacterSummary>(), decoded.characters)
        assertEquals(-1, decoded.selectedIndex)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsSelectedIndexOutsideList() {
        CharacterListCodec.encode(listOf(CharacterSummary("勇者", "战士", 1)), 2)
    }
}
