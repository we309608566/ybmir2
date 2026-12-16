package com.mir2.android.engine;

import org.junit.Test;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import static org.junit.Assert.*;

public class Mir2ResourcePathsTest {
    @Test public void resolvesExpectedExternalDirectoriesWithoutCreatingThem() throws Exception {
        Path temp = Files.createTempDirectory("mir2-resources");
        Mir2ResourcePaths paths = new Mir2ResourcePaths(temp.toFile());
        assertEquals(new File(temp.toFile(), "data"), paths.data());
        assertEquals(Arrays.asList("data", "map", "wav"), paths.missingDirectories());
        assertFalse(paths.isReady());
        assertFalse(paths.root().exists() && paths.data().exists());
    }

    @Test public void reportsReadyOnlyWhenAllThreeDirectoriesExist() throws Exception {
        Path temp = Files.createTempDirectory("mir2-resources");
        Mir2ResourcePaths paths = new Mir2ResourcePaths(temp.toFile());
        Files.createDirectories(paths.data().toPath());
        Files.createDirectories(paths.map().toPath());
        Files.createDirectories(paths.wav().toPath());
        assertTrue(paths.isReady());
        assertTrue(paths.missingDirectories().isEmpty());
    }

    @Test public void resolvesFilesInsideRoot() throws Exception {
        Path temp = Files.createTempDirectory("mir2-resources");
        Mir2ResourcePaths paths = new Mir2ResourcePaths(temp.toFile());
        assertEquals(new File(temp.toFile(), "data/ChrSel.wzl").getCanonicalFile(),
                paths.resolve("data/ChrSel.wzl"));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsTraversalOutsideResourceRoot() throws Exception {
        Path temp = Files.createTempDirectory("mir2-resources");
        new Mir2ResourcePaths(temp.toFile()).resolve("../outside/file.dat");
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsAbsoluteResourcePath() throws Exception {
        Path temp = Files.createTempDirectory("mir2-resources");
        new Mir2ResourcePaths(temp.toFile()).resolve(new File(temp.toFile(), "outside.dat").getAbsolutePath());
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsEmptyResourcePath() throws Exception {
        Path temp = Files.createTempDirectory("mir2-resources");
        new Mir2ResourcePaths(temp.toFile()).resolve("  ");
    }
}
