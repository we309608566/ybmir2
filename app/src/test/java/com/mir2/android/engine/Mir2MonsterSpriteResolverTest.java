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

    @Test public void unsupportedRacesAndInvalidFramesDoNotGuessResourceIndexes() {
        assertNull(Mir2MonsterSpriteResolver.resolve(
                19, 27, 0, Mir2MonsterSpriteResolver.Action.STAND, 0));
        assertNull(Mir2MonsterSpriteResolver.resolve(
                18, 27, 0, Mir2MonsterSpriteResolver.Action.STAND, 4));
        assertNull(Mir2MonsterSpriteResolver.resolve(
                18, 27, 8, Mir2MonsterSpriteResolver.Action.STAND, 0));
    }
}
