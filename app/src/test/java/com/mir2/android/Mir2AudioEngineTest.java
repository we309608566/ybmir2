package com.mir2.android;

import org.junit.Test;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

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

    @Test public void parsesOriginalSoundListWithSparseIndicesAndComments() {
        List<String> sounds = Mir2AudioEngine.parseSoundList(Arrays.asList(
                "; original sound table",
                "// additional comment form",
                "",
                "0: Login.wav",
                "2: effects/hit.wav",
                "1: ignored-out-of-order.wav",
                "3: ../outside.wav",
                "4 effects" + (char) 92 + "run.wav",
                "5=effects/swing.wav",
                "6 effects/file=name.wav",
                "bad: not-a-sound.wav"));
        assertEquals(7, sounds.size());
        assertEquals("Login.wav", sounds.get(0));
        assertEquals("", sounds.get(1));
        assertEquals("effects/hit.wav", sounds.get(2));
        assertEquals("", sounds.get(3));
        assertEquals("effects/run.wav", sounds.get(4));
        assertEquals("effects/swing.wav", sounds.get(5));
        assertEquals("effects/file=name.wav", sounds.get(6));
    }

    @Test public void resolvesOriginalMapMusicOutsideWavDirectory() throws Exception {
        Path root = Files.createTempDirectory("mir2-map-music");
        Path wav = Files.createDirectories(root.resolve("wav"));
        Path music = Files.createDirectories(root.resolve("Music/zone"));
        Path track = Files.createFile(music.resolve("23.mp3"));
        assertEquals(track.toFile().getCanonicalPath(),
                Mir2AudioEngine.resolveMapMusicFile(wav.toFile(), "zone/23.mp3").getCanonicalPath());
        try {
            Mir2AudioEngine.resolveMapMusicFile(wav.toFile(), "../wav/sound.wav");
            fail("map music paths must remain below the Music directory");
        } catch (IllegalArgumentException expected) { }
    }

    @Test public void rejectsOutOfRangeSoundListIndices() {
        List<String> sounds = Mir2AudioEngine.parseSoundList(Arrays.asList(
                "-1: invalid.wav",
                "4096: too-many.wav",
                "0: valid.wav"));
        assertEquals(1, sounds.size());
        assertEquals("valid.wav", sounds.get(0));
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
