package com.mir2.server

import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DbAccountTest {
    @Test
    fun registersUniqueAccountsAndChangesPasswordOnlyWithCorrectOldPassword() {
        val file = File.createTempFile("mir2-account", ".db")
        try {
            Db(file).use { db ->
                assertFalse(db.registerAccount("short", "12345"))
                assertTrue(db.registerAccount("tester", "first-pass"))
                assertFalse(db.registerAccount("tester", "another-pass"))
                assertTrue(db.authenticate("tester", "first-pass"))
                assertTrue(db.authenticate("123456", "123456")) // legacy seed upgrades on successful login
                assertTrue(db.changePassword("123456", "123456", "secure-pass"))
                assertFalse(db.authenticate("123456", "123456"))
                assertTrue(db.authenticate("123456", "secure-pass"))
                assertFalse(db.changePassword("tester", "wrong-pass", "new-pass"))
                assertTrue(db.changePassword("tester", "first-pass", "new-pass"))
                assertFalse(db.authenticate("tester", "first-pass"))
                assertTrue(db.authenticate("tester", "new-pass"))
                assertTrue(db.createCharacter("tester", "NewHero", "战士"))
                assertTrue(db.createCharacter("tester", "MageHero", "法师", "女"))
                assertEquals("女", db.character("tester", "MageHero")?.gender)
                assertEquals(listOf("NewHero", "MageHero"), db.characters("tester").map { it.name })
                assertEquals(listOf("男", "女"), db.characters("tester").map { it.gender })
                assertEquals("NewHero", db.character("tester", "NewHero")?.name)
                assertEquals("女", db.character("tester", "MageHero")?.gender)
                assertTrue(db.deleteCharacter("tester", "NewHero"))
                assertNull(db.character("tester", "NewHero"))
                assertEquals(listOf("MageHero"), db.characters("tester").map { it.name })
            }
        } finally {
            file.delete()
        }
    }
}
