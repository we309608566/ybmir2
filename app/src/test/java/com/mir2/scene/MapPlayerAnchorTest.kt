package com.mir2.scene

import org.junit.Assert.assertEquals
import org.junit.Test

class MapPlayerAnchorTest {
    @Test
    fun playerDrawOriginUsesWILHotspotWithoutBitmapRecenter() {
        assertEquals(120f to 230f, playerSpriteOrigin(100f, 200f, 20, 30))
    }

    @Test
    fun playerDrawOriginPreservesNegativeHotspotOffsets() {
        assertEquals(92f to 187f, playerSpriteOrigin(100f, 200f, -8, -13))
    }

    @Test
    fun zeroHotspotKeepsActorMapOrigin() {
        assertEquals(100f to 200f, playerSpriteOrigin(100f, 200f, 0, 0))
    }
}
