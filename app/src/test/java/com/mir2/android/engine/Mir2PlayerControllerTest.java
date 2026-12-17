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

    @Test public void targetFacingUsesAllEightOriginalDirectionsAndKeepsFallbackAtSameTile() {
        int[][] targets = {
                {5, 4}, {6, 4}, {6, 5}, {6, 6},
                {5, 6}, {4, 6}, {4, 5}, {4, 4}
        };
        for (int direction = 0; direction < targets.length; direction++) {
            assertEquals(direction, Mir2PlayerController.directionToward(
                    5, 5, targets[direction][0], targets[direction][1], 3));
        }
        assertEquals(3, Mir2PlayerController.directionToward(5, 5, 5, 5, 3));
    }

    @Test public void usesOriginalStandWalkAndRunFrameRanges() throws Exception {
        Mir2PlayerController player = new Mir2PlayerController(5, 5, 2, 0, 0, 0, 0);
        assertEquals(16, player.bodyFrameIndex());
        assertTrue(player.move(2, false, collision(20, 20, -1, -1)));
        assertEquals(80, player.bodyFrameIndex());
        player.advanceAnimation(90);
        assertEquals(81, player.bodyFrameIndex());
        assertTrue(player.move(2, true, collision(20, 20, -1, -1)));
        assertEquals(144, player.bodyFrameIndex());
    }

    @Test public void basicAndHeavyAttacksUseOriginalOneShotFrameBands() {
        Mir2PlayerController player = new Mir2PlayerController(5, 5, 4, 0, 0, 0, 0);
        player.beginAttack(Mir2LocalProtocolServer.CM_HIT, 4);
        assertEquals(Mir2PlayerController.Motion.ATTACK, player.motion());
        assertEquals(232, player.bodyFrameIndex());
        player.advanceAnimation(85L * 5L);
        assertEquals(237, player.bodyFrameIndex());
        player.advanceAnimation(85L);
        assertEquals(Mir2PlayerController.Motion.STAND, player.motion());
        assertEquals(32, player.bodyFrameIndex());

        player.beginAttack(Mir2LocalProtocolServer.CM_HEAVY_HIT, 4);
        assertEquals(Mir2PlayerController.Motion.HEAVY_HIT, player.motion());
        assertEquals(296, player.bodyFrameIndex());
        player.advanceAnimation(90L * 6L);
        assertEquals(Mir2PlayerController.Motion.STAND, player.motion());
        assertEquals(32, player.bodyFrameIndex());
    }

    @Test public void spellUsesOriginalHumanActSpellBandAndOneShotTiming() {
        Mir2PlayerController player = new Mir2PlayerController(5, 5, 4, 0, 0, 0, 0);
        player.beginSpell();
        assertEquals(Mir2PlayerController.Motion.SPELL, player.motion());
        assertEquals(424, player.bodyFrameIndex());
        player.advanceAnimation(60L * 5L);
        assertEquals(429, player.bodyFrameIndex());
        player.advanceAnimation(60L);
        assertEquals(Mir2PlayerController.Motion.STAND, player.motion());
        assertEquals(32, player.bodyFrameIndex());
    }

    @Test public void humanStruckDeathAndSitUseOriginalDelphiFrameBands() {
        Mir2PlayerController player = new Mir2PlayerController(5, 5, 4, 0, 0, 0, 0);
        player.beginStruck();
        assertEquals(Mir2PlayerController.Motion.STRUCK, player.motion());
        assertEquals(504, player.bodyFrameIndex());
        player.advanceAnimation(140);
        assertEquals(506, player.bodyFrameIndex());
        player.advanceAnimation(70);
        assertEquals(Mir2PlayerController.Motion.STAND, player.motion());

        player.beginDeath();
        assertEquals(568, player.bodyFrameIndex());
        player.advanceAnimation(480);
        assertEquals(Mir2PlayerController.Motion.DIE, player.motion());
        assertEquals(571, player.bodyFrameIndex());

        player.beginSitDown();
        assertEquals(488, player.bodyFrameIndex());
        player.advanceAnimation(600);
        assertEquals(Mir2PlayerController.Motion.SIT_DOWN, player.motion());
        assertEquals(489, player.bodyFrameIndex());

        player.beginBigHit(4);
        assertEquals(Mir2PlayerController.Motion.BIG_HIT, player.motion());
        assertEquals(360, player.bodyFrameIndex());
        player.advanceAnimation(70L * 7L);
        assertEquals(367, player.bodyFrameIndex());
        player.advanceAnimation(70);
        assertEquals(Mir2PlayerController.Motion.STAND, player.motion());
    }

    @Test public void humanSpriteIndicesUseServerDressHairWeaponGenderAndDirection() {
        Mir2PlayerController player = new Mir2PlayerController(5, 5, 2, 3, 4, 5, 1);
        assertEquals(1816, player.bodyFrameIndex());
        assertEquals(6616, player.hairFrameIndex());
        assertEquals(2416, player.weaponFrameIndex());
        player.applyServerPosition(6, 7, 5, false);
        assertEquals(1904, player.bodyFrameIndex());
        assertEquals(6704, player.hairFrameIndex());
        assertEquals(2504, player.weaponFrameIndex());
    }

    @Test public void walkAndRunAnimationsLoopUntilMovementStops() throws Exception {
        Mir2PlayerController player = new Mir2PlayerController(5, 5, 2, 0, 0, 0, 0);
        Mir2MapCollision map = collision(20, 20, -1, -1);
        assertTrue(player.move(2, false, map));
        player.advanceAnimation(6L * 90L);
        assertEquals(Mir2PlayerController.Motion.WALK, player.motion());
        assertEquals(80, player.bodyFrameIndex());
        assertTrue(player.move(2, true, map));
        player.advanceAnimation(6L * 120L);
        assertEquals(Mir2PlayerController.Motion.RUN, player.motion());
        assertEquals(144, player.bodyFrameIndex());
        player.stop();
        assertEquals(Mir2PlayerController.Motion.STAND, player.motion());
        assertEquals(16, player.bodyFrameIndex());
    }

    @Test public void hugeAnimationDeltaDoesNotOverflowAndKeepsFrameCycleBounded() throws Exception {
        Mir2PlayerController player = new Mir2PlayerController(5, 5, 2, 0, 0, 0, 0);
        assertTrue(player.move(2, false, collision(20, 20, -1, -1)));
        player.advanceAnimation(Long.MAX_VALUE);
        assertEquals(Mir2PlayerController.Motion.WALK, player.motion());
        int frame = player.bodyFrameIndex();
        assertTrue(frame >= 80 && frame <= 85);
        player.advanceAnimation(1);
        assertTrue(player.bodyFrameIndex() >= 80 && player.bodyFrameIndex() <= 85);
    }

    @Test public void repeatedServerAcknowledgementsPreserveMovementAnimationProgress() {
        Mir2PlayerController player = new Mir2PlayerController(5, 5, 2, 0, 0, 0, 0);
        player.applyServerPosition(6, 5, 2, true);
        player.advanceAnimation(240);
        int frameBeforeAck = player.bodyFrameIndex();
        player.applyServerPosition(7, 5, 2, true);
        assertEquals(frameBeforeAck, player.bodyFrameIndex());
        player.applyServerPosition(7, 6, 3, true);
        assertEquals(152, player.bodyFrameIndex());
        player.applyServerPosition(8, 6, 3, false);
        assertEquals(88, player.bodyFrameIndex());
    }

    @Test public void validatesServerAcknowledgementsAgainstEveryWalkAndRunCell() throws Exception {
        Mir2PlayerController player = new Mir2PlayerController(2, 2, 2, 0, 0, 0, 0);
        Mir2MapCollision clear = collision(8, 8, -1, -1);
        assertTrue(player.isValidServerPosition(3, 2, 2, false, clear));
        assertFalse(player.isValidServerPosition(4, 2, 2, false, clear));
        assertTrue(player.isValidServerPosition(4, 2, 2, true, clear));
        assertFalse(player.isValidServerPosition(3, 2, 2, true, clear));
        assertFalse(player.isValidServerPosition(2, 3, 2, false, clear));
    }

    @Test public void rejectsServerRunThatCrossesBlockedIntermediateCell() throws Exception {
        Mir2PlayerController player = new Mir2PlayerController(2, 2, 2, 0, 0, 0, 0);
        Mir2MapCollision blocked = collision(8, 8, 3, 2);
        assertFalse(player.isValidServerPosition(4, 2, 2, true, blocked));
        assertFalse(player.isValidServerPosition(3, 2, 2, false, blocked));
    }

    @Test public void walkMovesOneCellAndRunMovesTwoCells() throws Exception {
        Mir2PlayerController player = new Mir2PlayerController(2, 2, 2, 0, 0, 0, 0);
        Mir2MapCollision map = collision(8, 8, -1, -1);
        assertTrue(player.move(2, false, map));
        assertEquals(3, player.tileX());
        assertTrue(player.move(4, true, map));
        assertEquals(4, player.tileY());
    }

    @Test public void runStopsBeforeBlockedIntermediateCell() throws Exception {
        Mir2PlayerController player = new Mir2PlayerController(2, 2, 2, 0, 0, 0, 0);
        Mir2MapCollision map = collision(8, 8, 4, 2);
        assertFalse(player.move(2, true, map));
        assertEquals(2, player.tileX());
        assertEquals(Mir2PlayerController.Motion.STAND, player.motion());
    }

    @Test public void mapsDirectionsToDelphiEightWayFrameBandsAndEquipmentLayers() throws Exception {
        Mir2PlayerController player = new Mir2PlayerController(5, 5, 0, 2, 3, 4, 1);
        assertEquals(1200, player.bodyFrameIndex());
        assertEquals(5400, player.hairFrameIndex());
        assertEquals(1800, player.weaponFrameIndex());
        assertTrue(player.move(7, false, collision(20, 20, -1, -1)));
        assertEquals(1200 + 64 + 7 * 8, player.bodyFrameIndex());
    }
}
