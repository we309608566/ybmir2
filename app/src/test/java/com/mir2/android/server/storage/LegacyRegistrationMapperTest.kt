package com.mir2.android.server.storage

import com.mir2.core.protocol.legacy.LegacyRegistrationData
import com.mir2.core.protocol.legacy.LegacyUserEntry
import com.mir2.core.protocol.legacy.LegacyUserEntryAdd
import org.junit.Assert.assertEquals
import org.junit.Test

class LegacyRegistrationMapperTest {
    @Test
    fun mapsBothLegacyRegistrationSegmentsToDatabaseColumns() {
        val data = LegacyRegistrationData(
            entry = LegacyUserEntry(
                account = "account",
                password = "password",
                userName = "player",
                ssNo = "id",
                phone = "phone",
                quiz = "question1",
                answer = "answer1",
                email = "mail@example.com"
            ),
            additional = LegacyUserEntryAdd(
                quiz2 = "question2",
                answer2 = "answer2",
                birthday = "1990/01/01",
                mobilePhone = "13800000000",
                memo = "memo",
                memo2 = "memo2"
            )
        )

        val mapped = data.toAccountRegistrationFields()
        assertEquals("player", mapped.userName)
        assertEquals("id", mapped.ssNo)
        assertEquals("phone", mapped.phone)
        assertEquals("question1", mapped.quiz)
        assertEquals("answer1", mapped.answer)
        assertEquals("mail@example.com", mapped.email)
        assertEquals("question2", mapped.quiz2)
        assertEquals("answer2", mapped.answer2)
        assertEquals("1990/01/01", mapped.birthday)
        assertEquals("13800000000", mapped.mobilePhone)
        assertEquals("memo", mapped.memo)
        assertEquals("memo2", mapped.memo2)
    }
}
