package com.mir2.android.engine;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

public class Mir2FootstepSoundSelectorTest {
    @Test public void mapsOriginalBackTileRangesToTerrainBands() {
        assertEquals(1, Mir2FootstepSoundSelector.baseIndex(1, 0, 0, 0));       // soil
        assertEquals(9, Mir2FootstepSoundSelector.baseIndex(331, 0, 0, 0));     // lawn
        assertEquals(13, Mir2FootstepSoundSelector.baseIndex(251, 0, 0, 0));    // rough
        assertEquals(5, Mir2FootstepSoundSelector.baseIndex(606, 0, 0, 0));     // stone
        assertEquals(21, Mir2FootstepSoundSelector.baseIndex(1826, 0, 0, 0));  // cave
        assertEquals(17, Mir2FootstepSoundSelector.baseIndex(3231, 0, 0, 0));  // wood
        assertEquals(25, Mir2FootstepSoundSelector.baseIndex(2076, 0, 0, 0));  // room
        assertEquals(29, Mir2FootstepSoundSelector.baseIndex(1801, 0, 0, 0));  // water
    }

    @Test public void middleAndFrontLayersOverrideBackTerrain() {
        assertEquals(1, Mir2FootstepSoundSelector.baseIndex(331, 0, 1, 0));
        assertEquals(9, Mir2FootstepSoundSelector.baseIndex(1, 0, 121, 0));
        assertEquals(5, Mir2FootstepSoundSelector.baseIndex(1, 0, 0, 222));
        assertEquals(17, Mir2FootstepSoundSelector.baseIndex(1, 0, 0, 3126));
        assertEquals(25, Mir2FootstepSoundSelector.baseIndex(1, 0, 0, 3317));
    }

    @Test public void selectsAlternatingWalkAndRunIndices() {
        assertEquals(1, Mir2FootstepSoundSelector.soundIndex(1, false, true));
        assertEquals(2, Mir2FootstepSoundSelector.soundIndex(1, false, false));
        assertEquals(3, Mir2FootstepSoundSelector.soundIndex(1, true, true));
        assertEquals(4, Mir2FootstepSoundSelector.soundIndex(1, true, false));
        assertEquals(31, Mir2FootstepSoundSelector.soundIndex(29, true, true));
        assertEquals(32, Mir2FootstepSoundSelector.soundIndex(29, true, false));
    }

    @Test public void rejectsInvalidTerrainBands() {
        try {
            Mir2FootstepSoundSelector.soundIndex(2, false, true);
            fail("Expected invalid sound band");
        } catch (IllegalArgumentException expected) {
            // Expected.
        }
    }
}
