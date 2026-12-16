package com.mir2.android.engine;

import org.junit.Test;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.junit.Assert.*;

public class Mir2AssetStoreTest {
    private static void createPair(Path data, String relative) throws Exception {
        Path image = data.resolve(relative);
        Files.createDirectories(image.getParent());
        byte[] wzl = new byte[83];
        ByteBuffer frame = ByteBuffer.wrap(wzl).order(ByteOrder.LITTLE_ENDIAN);
        frame.putInt(44, 1);
        frame.position(64);
        frame.put((byte) 6).put((byte) 0).putShort((short) 0);
        frame.putShort((short) 1).putShort((short) 1);
        frame.putShort((short) -2).putShort((short) 4);
        frame.putInt(3).put(new byte[]{3, 2, 1});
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
