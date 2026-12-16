package com.mir2.android.engine;

import org.junit.Test;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.junit.Assert.*;

public class Mir2PlayerControllerTest {
    private static Mir2MapCollision collision(int width, int height, int blockedX, int blockedY) throws Exception {
        Path root = Files.createTempDirectory("mir2-player-map");
        ByteBuffer data = ByteBuffer.allocate(52 + width * height * 12).order(ByteOrder.LITTLE_ENDIAN);
        data.putShort((short) width).putShort((short) height);
        data.position(52);
        for (int x = 0; x < width; x++) {
            for (int y = 0; y < height; y++) {
                data.putShort((short) ((x == blockedX && y == blockedY) ? 0x8000 : 0));
                data.putShort((short) 0).putShort((short) 0);
                data.put(new byte[6]);
            }
        }
        Path file = root.resolve("world.map");
        Files.write(file, data.array());
        Mir2MapFile map = Mir2MapFile.open(file.toFile());
        return new Mir2MapCollision(map);
    }

    @Test public void usesOriginalStandWalkAndRunFrameRanges() {
        Mir2PlayerController player = new Mir2PlayerController(5, 5, 2, 0, 0, 0, 0);
        assertEquals(16, player.bodyFrameIndex());
        assertTrue(player.move(2, false, safeCollision()));
        assertEquals(80, player.bodyFrameIndex());
        player.advanceAnimation(90);
        assertEquals(81, player.bodyFrameIndex());
        assertTrue(player.move(2, true, safeCollision()));
        assertEquals(144, player.bodyFrameIndex());
    }

    @Test public void walkMovesOneCellAndRunMovesTwoCells() throws Exception {
        Mir2PlayerController player = new Mir2PlayerController(2, 2, 2, 0, 0, 0, 0);
        Mir2MapCollision map = collision(8, 8, -1, -1);
        assertTrue(player.move(2, false, map));
        assertEquals(3, player.tileX());
        assertTrue(player.move(4, true, map));
        assertEquals(5, player.tileY());
    }

    @Test public void runStopsBeforeBlockedIntermediateCell() throws Exception {
        Mir2PlayerController player = new Mir2PlayerController(2, 2, 2, 0, 0, 0, 0);
        Mir2MapCollision map = collision(8, 8, 4, 2);
        assertFalse(player.move(2, true, map));
        assertEquals(2, player.tileX());
        assertEquals(Mir2PlayerController.Motion.STAND, player.motion());
    }

    @Test public void mapsDirectionsToDelphiEightWayFrameBandsAndEquipmentLayers() {
        Mir2PlayerController player = new Mir2PlayerController(0, 0, 0, 2, 3, 4, 1);
        assertEquals(1200, player.bodyFrameIndex());
        assertEquals(0, player.hairFrameIndex() - 1200);
        assertEquals(1800, player.weaponFrameIndex());
        assertTrue(player.move(7, false, safeCollision()));
        assertEquals(1200 + 64 + 7 * 8, player.bodyFrameIndex());
    }

    private static Mir2MapCollision safeCollision() {
        return new Mir2MapCollision(new EmptyMapFile());
    }

    /** A minimal map facade is not injectable, so use a one-cell fixture for unit movement tests. */
    private static final class EmptyMapFile extends Mir2MapFile {
        private EmptyMapFile() { super(null, 1, 1, "", 0); }
    }
}
