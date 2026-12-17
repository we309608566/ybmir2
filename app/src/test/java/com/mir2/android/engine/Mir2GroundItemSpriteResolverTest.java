package com.mir2.android.engine;

import org.junit.Test;

import static org.junit.Assert.*;

public class Mir2GroundItemSpriteResolverTest {
    @Test public void mapsGroundItemLooksDirectlyIntoDnItemsLibrary() {
        Mir2GroundItemSpriteResolver.FrameRef frame = Mir2GroundItemSpriteResolver.resolve(42);
        assertNotNull(frame);
        assertEquals("DnItems.wzl", frame.libraryPath);
        assertEquals(42, frame.frameIndex);
    }

    @Test public void rejectsMissingOrOutOfRangeGroundItemLooks() {
        assertNull(Mir2GroundItemSpriteResolver.resolve(-1));
        assertNull(Mir2GroundItemSpriteResolver.resolve(WzlWzxLibrary.MAX_FRAMES));
    }
}
