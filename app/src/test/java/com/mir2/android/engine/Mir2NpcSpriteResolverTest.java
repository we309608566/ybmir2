package com.mir2.android.engine;

import org.junit.Test;

import static org.junit.Assert.*;

public class Mir2NpcSpriteResolverTest {
    @Test public void resolvesOriginalNpcAppearanceOffsetsAndIdleDirections() {
        Mir2NpcSpriteResolver.FrameRef common = Mir2NpcSpriteResolver.resolve(1, 2, 3);
        assertNotNull(common);
        assertEquals("Npc.wzl", common.libraryPath);
        assertEquals(83, common.frameIndex);

        Mir2NpcSpriteResolver.FrameRef merchant23 = Mir2NpcSpriteResolver.resolve(23, 0, 2);
        assertNotNull(merchant23);
        assertEquals(1382, merchant23.frameIndex);

        Mir2NpcSpriteResolver.FrameRef appearance24 = Mir2NpcSpriteResolver.resolve(24, 1, 3);
        assertNotNull(appearance24);
        assertEquals(1513, appearance24.frameIndex);

        Mir2NpcSpriteResolver.FrameRef appearance27 = Mir2NpcSpriteResolver.resolve(27, 2, 0);
        assertNotNull(appearance27);
        assertEquals(1700, appearance27.frameIndex);
    }

    @Test public void resolvesLaterNpcAppearanceBandsFromOriginalOffsetTable() {
        assertEquals(2160, Mir2NpcSpriteResolver.resolve(35, 0, 0).frameIndex);
        assertEquals(2700, Mir2NpcSpriteResolver.resolve(48, 0, 0).frameIndex);
        assertEquals(2960, Mir2NpcSpriteResolver.resolve(52, 0, 0).frameIndex);
        assertEquals(3270, Mir2NpcSpriteResolver.resolve(58, 0, 0).frameIndex);
        assertEquals(4150, Mir2NpcSpriteResolver.resolve(83, 0, 0).frameIndex);
    }

    @Test public void resolvesOriginalMa46TwentyFrameNonDirectionalStandBand() {
        assertEquals(20, Mir2NpcSpriteResolver.animationFrameCount(42));
        assertEquals(100, Mir2NpcSpriteResolver.animationFrameDurationMs(42));
        Mir2NpcSpriteResolver.FrameRef effect42 = Mir2NpcSpriteResolver.resolve(42, 0, 0);
        assertEquals(2580, effect42.frameIndex);
        assertTrue(effect42.additive);
        assertEquals(71f, effect42.anchorOffsetX, 0f);
        assertEquals(5f, effect42.anchorOffsetY, 0f);
        assertEquals(2599, Mir2NpcSpriteResolver.resolve(42, 2, 19).frameIndex);
        Mir2NpcSpriteResolver.FrameRef effect44 = Mir2NpcSpriteResolver.resolve(44, 1, 0);
        assertEquals(2640, effect44.frameIndex);
        assertEquals(7f, effect44.anchorOffsetX, 0f);
        assertEquals(12f, effect44.anchorOffsetY, 0f);
        assertFalse(Mir2NpcSpriteResolver.resolve(41, 0, 0).additive);
        assertNull(Mir2NpcSpriteResolver.resolve(42, 0, 20));
    }

    @Test public void returnsNoBodyForInvalidNpcAppearancesAndFrames() {
        assertNull(Mir2NpcSpriteResolver.resolve(-1, 0, 0));
        assertNull(Mir2NpcSpriteResolver.resolve(1, 8, 0));
        assertNull(Mir2NpcSpriteResolver.resolve(1, 0, 4));
        assertNull(Mir2NpcSpriteResolver.resolve(84, 0, 0));
    }
}
