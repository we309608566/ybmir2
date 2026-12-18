package com.mir2.server

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class WorldMovementTest {
    @Test
    fun enforcesWalkRunIntervalsAndRejectsOutOfBoundsCoordinates() {
        val file = File.createTempFile("mir2-world", ".db")
        try {
            val db = Db(file)
            try {
                val world = World(db)
                val session = world.session("test-session")
                assertTrue(world.login(session, "123456", "123456"))
                val character = world.selectCharacter(session)!!
                assertEquals(100, character.x)

                assertNotNull(world.move(session, 2, 101, 100, running = false))
                session.lastMoveNanos = System.nanoTime() - 200_000_000L
                assertNull(world.move(session, 2, 102, 100, running = false))
                assertNotNull(world.move(session, 2, 102, 100, running = true))
                assertNull(world.move(session, 2, 256, 100, running = true))
                assertNull(world.move(session, 4, 103, 100, running = true))
            } finally {
                db.close()
            }
        } finally {
            file.delete()
        }
    }
}
