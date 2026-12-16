package com.mir2.android.engine;

import org.junit.Test;
import org.junit.Assume;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.junit.Assert.*;

public class Mir2MapCatalogTest {
    private static void writeMap(Path path, String title) throws Exception {
        byte[] titleBytes = title.getBytes(Charset.forName("GBK"));
        ByteBuffer data = ByteBuffer.allocate(52 + 2 * 3 * Mir2MapFile.CELL_BYTES).order(ByteOrder.LITTLE_ENDIAN);
        data.putShort((short) 2).putShort((short) 3);
        data.put((byte) titleBytes.length).put(titleBytes);
        data.position(52);
        data.put(new byte[2 * 3 * Mir2MapFile.CELL_BYTES]);
        Files.createDirectories(path.getParent());
        Files.write(path, data.array());
    }

    @Test public void identifiesBiqiByTitleWithoutAssumingMapId() throws Exception {
        Path root = Files.createTempDirectory("mir2-map-catalog");
        Files.createDirectories(root.resolve("data"));
        Path map = Files.createDirectories(root.resolve("map"));
        Files.createDirectories(root.resolve("wav"));
        writeMap(map.resolve("other.map"), "Forest");
        writeMap(map.resolve("city-03.map"), "Biqi");
        Mir2MapCatalog.Entry biqi = new Mir2MapCatalog(new Mir2ResourcePaths(root.toFile())).findBiqi();
        assertEquals("city-03.map", biqi.file.getName());
        assertEquals("Biqi", biqi.title);
        assertEquals(2, biqi.width);
        assertEquals(3, biqi.height);
    }

    @Test public void discoversNestedChineseBiqiMapByItsDelphiTitle() throws Exception {
        Path root = Files.createTempDirectory("mir2-map-nested");
        Files.createDirectories(root.resolve("data"));
        Path map = Files.createDirectories(root.resolve("map"));
        Files.createDirectories(root.resolve("wav"));
        Path nested = Files.createDirectories(map.resolve("region").resolve("city"));
        writeMap(nested.resolve("0.map"), "比奇");
        Mir2MapCatalog.Entry biqi = new Mir2MapCatalog(new Mir2ResourcePaths(root.toFile())).findBiqi();
        assertEquals("0.map", biqi.file.getName());
        assertEquals("比奇", biqi.title);
        assertEquals(nested.resolve("0.map").toFile().getCanonicalFile(), biqi.file.getCanonicalFile());
    }

    @Test public void ignoresDirectorySymlinkCyclesWhenThePlatformSupportsThem() throws Exception {
        Path root = Files.createTempDirectory("mir2-map-cycle");
        Files.createDirectories(root.resolve("data"));
        Path map = Files.createDirectories(root.resolve("map"));
        Files.createDirectories(root.resolve("wav"));
        Path nested = Files.createDirectories(map.resolve("nested"));
        writeMap(nested.resolve("Biqi.map"), "Biqi");
        try {
            Files.createSymbolicLink(nested.resolve("back-to-map"), map);
        } catch (UnsupportedOperationException | IOException | SecurityException unavailable) {
            Assume.assumeNoException(unavailable);
        }
        Mir2MapCatalog catalog = new Mir2MapCatalog(new Mir2ResourcePaths(root.toFile()));
        assertEquals(1, catalog.scan().size());
        assertEquals("Biqi", catalog.findBiqi().title);
    }

    @Test(expected = IOException.class)
    public void reportsMissingBiqiInsteadOfSelectingAnArbitraryMap() throws Exception {
        Path root = Files.createTempDirectory("mir2-no-biqi");
        Files.createDirectories(root.resolve("data"));
        Path map = Files.createDirectories(root.resolve("map"));
        Files.createDirectories(root.resolve("wav"));
        writeMap(map.resolve("forest.map"), "Forest");
        new Mir2MapCatalog(new Mir2ResourcePaths(root.toFile())).findBiqi();
    }
}
