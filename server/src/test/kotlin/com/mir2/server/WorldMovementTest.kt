package com.mir2.server

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile

class WorldMovementTest {
    @Test
    fun rejectsMovingIntoAnotherActiveCharacterTile() {
        val file = File.createTempFile("mir2-occupancy", ".db")
        try {
            Db(file).use { db ->
                assertTrue(db.registerAccount("other", "second-pass"))
                assertTrue(db.createCharacter("other", "OtherHero", "战士"))
                val world = World(db)
                val first = world.session("first-session")
                val second = world.session("second-session")
                assertTrue(world.login(first, "123456", "123456"))
                assertTrue(world.login(second, "other", "second-pass"))
                assertNotNull(world.selectCharacter(first))
                assertNotNull(world.selectCharacter(second, "OtherHero"))
                assertNotNull(world.enterMap(first))
                assertNotNull(world.enterMap(second))
                assertNotNull(world.move(first, 2, 101, 100, running = false))
                assertNull(world.move(second, 2, 101, 100, running = false))
            }
        } finally {
            file.delete()
        }
    }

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
                assertNull(world.move(session, 2, 101, 100, running = false))
                assertNotNull(world.enterMap(session))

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
    @Test
    fun runningCannotSkipBlockedTilesOrCutBlockedDiagonalCorners() {
        val dbFile = File.createTempFile("mir2-world-path", ".db")
        val mapFile = File.createTempFile("mir2-world-path", ".map")
        try {
            val width = 103
            val height = 101
            RandomAccessFile(mapFile, "rw").use { raf ->
                raf.write(width and 0xff)
                raf.write((width ushr 8) and 0xff)
                raf.write(height and 0xff)
                raf.write((height ushr 8) and 0xff)
                raf.write(ByteArray(48))
                for (x in 0 until width) for (y in 0 until height) {
                    val cell = ByteArray(12)
                    if (x == 101 && y == 100) cell[1] = 0x80.toByte()
                    raf.write(cell)
                }
            }
            val db = Db(dbFile)
            try {
                val world = World(db, CollisionMap.load(mapFile))
                val session = world.session("path-test")
                assertTrue(world.login(session, "123456", "123456"))
                assertEquals(100, world.selectCharacter(session)!!.x)
                assertNotNull(world.enterMap(session))
                assertNull(world.move(session, 2, 102, 100, running = true))
                assertNull(world.move(session, 1, 101, 99, running = true))
                assertEquals(100, session.character?.x)
                assertEquals(100, session.character?.y)
            } finally {
                db.close()
            }
        } finally {
            dbFile.delete()
            mapFile.delete()
        }
    }

    @Test
    fun activePlayersCannotMoveIntoAnotherPlayersOccupiedTile() {
        val file = File.createTempFile("mir2-world-occupied", ".db")
        try {
            Db(file).use { db ->
                assertTrue(db.registerAccount("tester", "pass123"))
                assertTrue(db.createCharacter("tester", "OtherHero", "战士"))
                val world = World(db)
                val first = world.session("first")
                val second = world.session("second")
                assertTrue(world.login(first, "123456", "123456"))
                assertTrue(world.login(second, "tester", "pass123"))
                assertNotNull(world.selectCharacter(first))
                assertNotNull(world.selectCharacter(second, "OtherHero"))
                assertNotNull(world.enterMap(first))
                assertNotNull(world.enterMap(second))
                assertNotNull(world.move(second, 2, 101, 100, running = false))
                assertNull(world.move(first, 2, 101, 100, running = false))
                assertEquals(100, first.character?.x)
                assertEquals(101, second.character?.x)
            }
        } finally {
            file.delete()
        }
    }

}
