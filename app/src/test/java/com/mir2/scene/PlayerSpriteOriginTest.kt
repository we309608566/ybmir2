package com.mir2.scene

import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerSpriteOriginTest {
    @Test
    fun appliesWzFrameHotspotsExactlyOnce() {
        assertEquals(508f to 284f, playerSpriteOrigin(500f, 300f, 8, -16))
    }

    @Test
    fun preservesNegativeHotspotsWithoutBitmapCentering() {
        assertEquals(492f to 316f, playerSpriteOrigin(500f, 300f, -8, 16))
    }

    @Test
    fun zeroHotspotKeepsActorMapAnchor() {
        assertEquals(500f to 300f, playerSpriteOrigin(500f, 300f, 0, 0))
    }
}
