package com.mir2.android;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

public class Mir2AudioEngineTest {
    @Test public void normalizesWindowsSeparatorsWithoutChangingRelativePath() {
        assertEquals("effects/hit.wav", Mir2AudioEngine.normalizeName("effects" + (char) 92 + "hit.wav"));
    }

    @Test public void rejectsAbsoluteAndTraversalPaths() {
        assertInvalid("/storage/emulated/0/mir2/wav/hit.wav");
        assertInvalid("../data/private.wav");
        assertInvalid("effects/../../private.wav");
        assertInvalid("C:\\\\temp\\\\hit.wav");
    }

    @Test public void requiresWavExtensionAndNonEmptyName() {
        assertInvalid("");
        assertInvalid("effects/hit.ogg");
        assertInvalid("effects/.");
        assertInvalid("effects//hit.wav");
    }

    private static void assertInvalid(String name) {
        try {
            Mir2AudioEngine.normalizeName(name);
            fail("Expected invalid WAV path: " + name);
        } catch (IllegalArgumentException expected) {
            // Expected: paths are restricted to non-empty relative WAV names.
        }
    }
}
