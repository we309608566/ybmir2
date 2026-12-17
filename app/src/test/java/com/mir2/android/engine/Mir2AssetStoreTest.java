package com.mir2.android.engine;

import org.junit.Test;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.junit.Assert.*;

public class Mir2AssetStoreTest {
    private static void createPair(Path data, String relative) throws Exception {
        createPair(data, relative, 1, 1);
    }

    private static void createPair(Path data, String relative, int width, int height) throws Exception {
        Path image = data.resolve(relative);
        Files.createDirectories(image.getParent());
        byte[] pixels = new byte[width * height * 3];
        for (int i = 0; i < pixels.length; i += 3) {
            pixels[i] = 3;
            pixels[i + 1] = 2;
            pixels[i + 2] = 1;
        }
        byte[] wzl = new byte[64 + 16 + pixels.length];
        ByteBuffer frame = ByteBuffer.wrap(wzl).order(ByteOrder.LITTLE_ENDIAN);
        frame.putInt(44, 1);
        frame.position(64);
        frame.put((byte) 6).put((byte) 0).putShort((short) 0);
        frame.putShort((short) width).putShort((short) height);
        frame.putShort((short) -2).putShort((short) 4);
        frame.putInt(pixels.length).put(pixels);
        Files.write(image, wzl);

        String indexName = relative.substring(0, relative.length() - 4) + ".wzx";
        Path indexFile = data.resolve(indexName);
        ByteBuffer index = ByteBuffer.allocate(52).order(ByteOrder.LITTLE_ENDIAN);
        index.position(44);
        index.putInt(1);
        index.putInt(64);
        Files.write(indexFile, index.array());
    }

    @Test public void readsFrameThroughExternalDataCatalog() throws Exception {
        Path root = Files.createTempDirectory("mir2-store");
        Path data = Files.createDirectories(root.resolve("data"));
        createPair(data, "ui/ChrSel.wzl");
        try (Mir2AssetStore store = new Mir2AssetStore(new Mir2ResourcePaths(root.toFile()), 2)) {
            WzlWzxLibrary.Frame frame = store.readFrame("UI/CHRSEL.WZL", 0);
            assertEquals(0xff010203, frame.pixel(0, 0));
            assertEquals(-2, frame.offsetX);
            assertEquals(4, frame.offsetY);
            assertEquals(1, store.cachedLibraryCount());
        }
    }


    @Test public void resolvesUniqueLibraryBasenameInsideNestedDataDirectory() throws Exception {
        Path root = Files.createTempDirectory("mir2-store-nested-basename");
        Path data = Files.createDirectories(root.resolve("data"));
        createPair(data, "ui/ChrSel.wzl");
        try (Mir2AssetStore store = new Mir2AssetStore(new Mir2ResourcePaths(root.toFile()), 2)) {
            WzlWzxLibrary.Frame frame = store.readFrame("ChrSel.wzl", 0);
            assertNotNull(frame);
            assertEquals(0xff010203, frame.pixel(0, 0));
        }
    }

    @Test public void rejectsAmbiguousBasenameInsteadOfChoosingArbitraryLibrary() throws Exception {
        Path root = Files.createTempDirectory("mir2-store-ambiguous-basename");
        Path data = Files.createDirectories(root.resolve("data"));
        createPair(data, "ui-a/ChrSel.wzl");
        createPair(data, "ui-b/ChrSel.wzl");
        try (Mir2AssetStore store = new Mir2AssetStore(new Mir2ResourcePaths(root.toFile()), 2)) {
            try {
                store.readFrame("ChrSel.wzl", 0);
                fail("ambiguous basename must not select an arbitrary library");
            } catch (java.io.IOException expected) {
                assertTrue(expected.getMessage().contains("Ambiguous resource basename"));
            }
        }
    }

    @Test public void reusesImmutableDecodedFrameFromFrameCache() throws Exception {
        Path root = Files.createTempDirectory("mir2-store-cache");
        Path data = Files.createDirectories(root.resolve("data"));
        createPair(data, "ui/ChrSel.wzl");
        try (Mir2AssetStore store = new Mir2AssetStore(new Mir2ResourcePaths(root.toFile()), 1, 1)) {
            WzlWzxLibrary.Frame first = store.readFrame("ui/ChrSel.wzl", 0);
            WzlWzxLibrary.Frame second = store.readFrame("UI/CHRSEL.WZL", 0);
            assertSame(first, second);
            assertEquals(1, store.cachedFrameCount());
        }
    }

    @Test public void cachesEmptySparseFramesToAvoidRepeatedLibraryReads() throws Exception {
        Path root = Files.createTempDirectory("mir2-store-empty-frame");
        Path data = Files.createDirectories(root.resolve("data"));
        Path image = data.resolve("empty.wzl");
        byte[] wzl = new byte[64];
        ByteBuffer.wrap(wzl).order(ByteOrder.LITTLE_ENDIAN).putInt(44, 1);
        Files.write(image, wzl);
        ByteBuffer index = ByteBuffer.allocate(52).order(ByteOrder.LITTLE_ENDIAN);
        index.position(44);
        index.putInt(1).putInt(0);
        Files.write(data.resolve("empty.wzx"), index.array());
        try (Mir2AssetStore store = new Mir2AssetStore(new Mir2ResourcePaths(root.toFile()), 1, 2)) {
            assertNull(store.readFrame("empty.wzl", 0));
            assertNull(store.readFrame("empty.wzl", 0));
            assertEquals(0, store.cachedFrameCount());
        }
    }

    @Test public void doesNotCacheAFrameThatExceedsTheDecodedPixelBudget() throws Exception {
        Path root = Files.createTempDirectory("mir2-store-pixel-budget");
        Path data = Files.createDirectories(root.resolve("data"));
        createPair(data, "large.wzl", 2, 1);
        try (Mir2AssetStore store = new Mir2AssetStore(
                new Mir2ResourcePaths(root.toFile()), 1, 8, 1)) {
            WzlWzxLibrary.Frame frame = store.readFrame("large.wzl", 0);
            assertNotNull(frame);
            assertEquals(2L, frame.pixelCount());
            assertEquals(0, store.cachedFrameCount());
        }
    }

    @Test(expected = java.io.IOException.class)
    public void rejectsUncataloguedResource() throws Exception {
        Path root = Files.createTempDirectory("mir2-store");
        Files.createDirectories(root.resolve("data"));
        try (Mir2AssetStore store = new Mir2AssetStore(new Mir2ResourcePaths(root.toFile()), 1)) {
            store.readFrame("missing.wzl", 0);
        }
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsTraversalInResourceName() throws Exception {
        Path root = Files.createTempDirectory("mir2-store");
        Files.createDirectories(root.resolve("data"));
        try (Mir2AssetStore store = new Mir2AssetStore(new Mir2ResourcePaths(root.toFile()), 1)) {
            store.readFrame("../outside.wzl", 0);
        }
    }
}
