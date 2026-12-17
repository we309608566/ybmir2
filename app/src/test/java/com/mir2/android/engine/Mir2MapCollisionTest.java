package com.mir2.android.engine;

import org.junit.Test;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.junit.Assert.*;

public class Mir2MapCollisionTest {
    private static Path mapFile(int width, int height, short[] back, short[] front,
                                int[] doors) throws Exception {
        Path root = Files.createTempDirectory("mir2-collision");
        ByteBuffer data = ByteBuffer.allocate(52 + width * height * 12).order(ByteOrder.LITTLE_ENDIAN);
        data.putShort((short) width).putShort((short) height);
        data.position(52);
        for (int x = 0; x < width; x++) {
            for (int y = 0; y < height; y++) {
                int i = x * height + y;
                data.putShort(back[i]).putShort((short) 0).putShort(front[i]);
                data.put((byte) (doors[i] & 0xff)).put((byte) ((doors[i] >>> 8) & 0xff));
                data.put((byte) 0).put((byte) 0).put((byte) 0).put((byte) 0);
            }
        }
        Path file = root.resolve("collision.map");
        Files.write(file, data.array());
        return file;
    }

    @Test public void convertsWorldPixelsTo48By32MapCells() throws Exception {
        Path file = mapFile(2, 2, new short[]{0, (short) 0x8000, (short) 0x8000, 0},
                new short[]{0, 0, 0, 0}, new int[4]);
        try (Mir2MapFile map = Mir2MapFile.open(file.toFile())) {
            Mir2MapCollision collision = new Mir2MapCollision(map);
            assertTrue(collision.canWalkAt(47.99f, 31.99f));
            assertFalse(collision.canWalkAt(48f, 0f));
            assertFalse(collision.canWalkAt(0f, 32f));
        }
    }

    @Test public void appliesOriginalDoorAndFlyBlockingRules() throws Exception {
        int[] doors = new int[3];
        doors[0] = 0x80; // door present, offset high bit clear => closed
        doors[1] = 0x8080; // door present and open
        Path file = mapFile(1, 3, new short[]{0, 0, 0},
                new short[]{0, 0, (short) 0x8000}, doors);
        try (Mir2MapFile map = Mir2MapFile.open(file.toFile())) {
            Mir2MapCollision collision = new Mir2MapCollision(map);
            assertFalse(collision.canWalkAt(1, 1));
            assertFalse(collision.canFlyAt(1, 1));
            assertTrue(collision.canWalkAt(1, 33));
            assertTrue(collision.canFlyAt(1, 33));
            assertFalse(collision.canWalkAt(1, 65));
            assertFalse(collision.canFlyAt(1, 65));
        }
    }

    @Test public void appliesAuthoritativeDoorOpenAndCloseOverrides() throws Exception {
        Path file = mapFile(1, 1, new short[]{0}, new short[]{0}, new int[]{0x80});
        try (Mir2MapFile map = Mir2MapFile.open(file.toFile())) {
            Mir2MapCollision collision = new Mir2MapCollision(map);
            assertFalse(collision.canWalkAt(1, 1));
            assertFalse("closed door must block both walking and flying", collision.canFlyAt(1, 1));
            collision.setDoorOpen(0, 0, true);
            assertTrue(collision.canWalkAt(1, 1));
            assertTrue("authoritative open-door state must also unblock flying", collision.canFlyAt(1, 1));
            assertTrue(collision.hasDoorOverride(0, 0));
            collision.setDoorOpen(0, 0, false);
            assertFalse(collision.canWalkAt(1, 1));
            assertFalse("authoritative close-door state must re-block flying", collision.canFlyAt(1, 1));
        }
    }

    @Test public void openingDoorDoesNotBypassUnderlyingWallFlags() throws Exception {
        Path file = mapFile(1, 2,
                new short[]{(short) 0x8000, 0},
                new short[]{0, (short) 0x8000},
                new int[]{0x80, 0x80});
        try (Mir2MapFile map = Mir2MapFile.open(file.toFile())) {
            Mir2MapCollision collision = new Mir2MapCollision(map);
            collision.setDoorOpen(0, 0, true);
            collision.setDoorOpen(0, 1, true);
            assertFalse("open door must not clear a blocked back layer", collision.canWalkAt(1, 1));
            assertFalse("open door must not clear a blocked front layer", collision.canWalkAt(1, 33));
            assertTrue("fly collision still ignores back-only blocking", collision.canFlyAt(1, 1));
            assertFalse("fly collision must retain front-layer blocking", collision.canFlyAt(1, 33));
        }
    }

    @Test public void ignoresDoorOverridesForOrdinaryMapCells() throws Exception {
        Path file = mapFile(1, 2, new short[]{0, (short) 0x8000},
                new short[]{0, 0}, new int[]{0, 0});
        try (Mir2MapFile map = Mir2MapFile.open(file.toFile())) {
            Mir2MapCollision collision = new Mir2MapCollision(map);
            assertTrue(collision.canWalkAt(1, 1));
            assertFalse(collision.canWalkAt(1, 33));
            collision.setDoorOpen(0, 0, false);
            collision.setDoorOpen(0, 1, true);
            assertFalse("ordinary floor must not become a closed door",
                    collision.hasDoorOverride(0, 0));
            assertFalse("ordinary wall must not receive a synthetic door override",
                    collision.hasDoorOverride(0, 1));
            assertTrue(collision.canWalkAt(1, 1));
            assertFalse(collision.canWalkAt(1, 33));
        }
    }

    @Test public void rejectsNonFiniteCoordinatesAndTreatsOutsideMapAsBlocked() throws Exception {
        Path file = mapFile(1, 1, new short[]{0}, new short[]{0}, new int[]{0});
        try (Mir2MapFile map = Mir2MapFile.open(file.toFile())) {
            Mir2MapCollision collision = new Mir2MapCollision(map);
            assertFalse(collision.canWalkAt(-1, 0));
            assertFalse(collision.canWalkAt(48, 0));
            try {
                collision.canWalkAt(Float.NaN, 0);
                fail("NaN must be rejected");
            } catch (IllegalArgumentException expected) { }
        }
    }
}
