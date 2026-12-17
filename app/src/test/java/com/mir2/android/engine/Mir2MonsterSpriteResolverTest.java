package com.mir2.android.engine;

import org.junit.Test;

import static org.junit.Assert.*;

public class Mir2MonsterSpriteResolverTest {
    @Test public void resolvesOriginalStrawmanLibraryAndAppearanceOffset() {
        Mir2MonsterSpriteResolver.FrameRef stand = Mir2MonsterSpriteResolver.resolve(
                18, 27, 0, Mir2MonsterSpriteResolver.Action.STAND, 0);
        assertNotNull(stand);
        assertEquals("Mon3.wzl", stand.libraryPath);
        assertEquals(2520, stand.frameIndex);
    }

    @Test public void usesMon1BasedResourceNamesForEveryVerifiedMA14Race() {
        for (int race : new int[]{13, 14, 17, 18, 23}) {
            Mir2MonsterSpriteResolver.FrameRef frame = Mir2MonsterSpriteResolver.resolve(
                    race, 27, 0, Mir2MonsterSpriteResolver.Action.STAND, 0);
            assertNotNull(frame);
            assertEquals("Mon3.wzl", frame.libraryPath);
            assertEquals(2520, frame.frameIndex);
        }
    }

    @Test public void resolvesOriginalDirectionAndWalkFrameStride() {
        Mir2MonsterSpriteResolver.FrameRef walk = Mir2MonsterSpriteResolver.resolve(
                18, 27, 3, Mir2MonsterSpriteResolver.Action.WALK, 2);
        assertNotNull(walk);
        assertEquals(2520 + 80 + 3 * 10 + 2, walk.frameIndex);
    }

    @Test public void usesOriginalMA14ActionTickIntervals() {
        assertEquals(200, Mir2MonsterSpriteResolver.frameDurationMs(18, Mir2MonsterSpriteResolver.Action.STAND));
        assertEquals(160, Mir2MonsterSpriteResolver.frameDurationMs(18, Mir2MonsterSpriteResolver.Action.WALK));
        assertEquals(100, Mir2MonsterSpriteResolver.frameDurationMs(18, Mir2MonsterSpriteResolver.Action.ATTACK));
        assertEquals(100, Mir2MonsterSpriteResolver.frameDurationMs(18, Mir2MonsterSpriteResolver.Action.STRUCK));
        assertEquals(120, Mir2MonsterSpriteResolver.frameDurationMs(18, Mir2MonsterSpriteResolver.Action.DIE));
        assertEquals(100, Mir2MonsterSpriteResolver.frameDurationMs(18, Mir2MonsterSpriteResolver.Action.DEATH));
        assertEquals(0, Mir2MonsterSpriteResolver.frameDurationMs(0, Mir2MonsterSpriteResolver.Action.STAND));
    }

    @Test public void resolvesAdditionalMa19AndMa20RaceFamilies() {
        Mir2MonsterSpriteResolver.FrameRef deerStand = Mir2MonsterSpriteResolver.resolve(
                52, 0, 0, Mir2MonsterSpriteResolver.Action.STAND, 0);
        assertNotNull(deerStand);
        assertEquals("Mon1.wzl", deerStand.libraryPath);
        assertEquals(0, deerStand.frameIndex);

        Mir2MonsterSpriteResolver.FrameRef deerDeath = Mir2MonsterSpriteResolver.resolve(
                52, 0, 7, Mir2MonsterSpriteResolver.Action.DEATH, 0);
        assertNotNull(deerDeath);
        assertEquals(347, deerDeath.frameIndex); // MA19 death has one frame per direction.

        Mir2MonsterSpriteResolver.FrameRef race41Death = Mir2MonsterSpriteResolver.resolve(
                41, 0, 7, Mir2MonsterSpriteResolver.Action.DEATH, 0);
        assertNotNull(race41Death);
        assertEquals(410, race41Death.frameIndex); // MA20 death has ten frames per direction.
        assertEquals(140, Mir2MonsterSpriteResolver.frameDurationMs(
                52, Mir2MonsterSpriteResolver.Action.DEATH));
        assertEquals(120, Mir2MonsterSpriteResolver.frameDurationMs(
                41, Mir2MonsterSpriteResolver.Action.ATTACK));
    }

    @Test public void exposesVerifiedActionFrameCounts() {
        assertEquals(4, Mir2MonsterSpriteResolver.frameCount(
                18, Mir2MonsterSpriteResolver.Action.STAND));
        assertEquals(2, Mir2MonsterSpriteResolver.frameCount(
                18, Mir2MonsterSpriteResolver.Action.STRUCK));
        assertEquals(1, Mir2MonsterSpriteResolver.frameCount(
                52, Mir2MonsterSpriteResolver.Action.DEATH));
        assertEquals(10, Mir2MonsterSpriteResolver.frameCount(
                41, Mir2MonsterSpriteResolver.Action.DEATH));
        assertEquals(0, Mir2MonsterSpriteResolver.frameCount(
                11, Mir2MonsterSpriteResolver.Action.STAND));
    }

    @Test public void unsupportedRacesAndInvalidFramesDoNotGuessResourceIndexes() {
        assertNull(Mir2MonsterSpriteResolver.resolve(
                11, 27, 0, Mir2MonsterSpriteResolver.Action.STAND, 0));
        assertNull(Mir2MonsterSpriteResolver.resolve(
                18, 27, 0, Mir2MonsterSpriteResolver.Action.STAND, 4));
        assertNull(Mir2MonsterSpriteResolver.resolve(
                18, 27, 8, Mir2MonsterSpriteResolver.Action.STAND, 0));
    }
}
