package com.mir2.android.engine;

import org.junit.Test;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.junit.Assert.*;

public class Mir2ResourceCatalogTest {
    @Test public void discoversCaseInsensitivePairsRecursively() throws Exception {
        Path root = Files.createTempDirectory("mir2-catalog");
        Path data = Files.createDirectories(root.resolve("data"));
        Path nested = Files.createDirectories(data.resolve("ui"));
        Files.write(nested.resolve("ChrSel.WZL"), new byte[]{1, 2});
        Files.write(nested.resolve("ChrSel.wzx"), new byte[]{3, 4});
        Mir2ResourceCatalog.Catalog catalog =
                new Mir2ResourceCatalog(new Mir2ResourcePaths(root.toFile())).scan();
        assertEquals(1, catalog.pairs.size());
        assertEquals(1, catalog.pairs(Mir2ResourceCatalog.Format.WZL_WZX).size());
        assertTrue(catalog.missingIndexes.isEmpty());
        assertTrue(catalog.orphanIndexes.isEmpty());
        assertTrue(catalog.isComplete());
        assertEquals("ChrSel.WZL", catalog.pairs.get(0).image.getName());
    }

    @Test public void discoversLegacyWilWixFallbackSeparately() throws Exception {
        Path root = Files.createTempDirectory("mir2-catalog");
        Path data = Files.createDirectories(root.resolve("data"));
        Files.write(data.resolve("Prguse.wil"), new byte[]{1, 2});
        Files.write(data.resolve("Prguse.wix"), new byte[]{3, 4});
        Mir2ResourceCatalog.Catalog catalog =
                new Mir2ResourceCatalog(new Mir2ResourcePaths(root.toFile())).scan();
        assertEquals(1, catalog.pairs(Mir2ResourceCatalog.Format.WIL_WIX).size());
        assertEquals(Mir2ResourceCatalog.Format.WIL_WIX, catalog.pairs.get(0).format);
        assertTrue(catalog.isComplete());
    }

    @Test public void discoversLegacyWilWixWithDoubledDotIndexName() throws Exception {
        Path root = Files.createTempDirectory("mir2-catalog-doubled-dot");
        Path data = Files.createDirectories(root.resolve("data"));
        Files.write(data.resolve("Deco.wil"), new byte[]{1, 2});
        Files.write(data.resolve("Deco..wix"), new byte[]{3, 4});
        Mir2ResourceCatalog.Catalog catalog =
                new Mir2ResourceCatalog(new Mir2ResourcePaths(root.toFile())).scan();
        assertEquals(1, catalog.pairs(Mir2ResourceCatalog.Format.WIL_WIX).size());
        assertTrue(catalog.missingIndexes.isEmpty());
        assertTrue(catalog.orphanIndexes.isEmpty());
    }

    @Test public void doesNotGuessWhenMultipleDoubledDotIndexesMatchOneWil() throws Exception {
        Path root = Files.createTempDirectory("mir2-catalog-ambiguous-doubled-dot");
        Path data = Files.createDirectories(root.resolve("data"));
        Files.write(data.resolve("Deco.wil"), new byte[]{1, 2});
        Files.write(data.resolve("Deco..wix"), new byte[]{3, 4});
        Files.write(data.resolve("Deco...wix"), new byte[]{5, 6});
        Mir2ResourceCatalog.Catalog catalog =
                new Mir2ResourceCatalog(new Mir2ResourcePaths(root.toFile())).scan();
        assertTrue(catalog.pairs(Mir2ResourceCatalog.Format.WIL_WIX).isEmpty());
        assertEquals(1, catalog.missingIndexes.size());
        assertEquals(2, catalog.orphanIndexes.size());
    }

    @Test public void reportsMissingAndOrphanIndexes() throws Exception {
        Path root = Files.createTempDirectory("mir2-catalog");
        Path data = Files.createDirectories(root.resolve("data"));
        Files.write(data.resolve("NoIndex.wzl"), new byte[]{1});
        Files.write(data.resolve("Orphan.wzx"), new byte[]{2});
        Mir2ResourceCatalog.Catalog catalog =
                new Mir2ResourceCatalog(new Mir2ResourcePaths(root.toFile())).scan();
        assertEquals(0, catalog.pairs.size());
        assertEquals(1, catalog.missingIndexes.size());
        assertEquals(1, catalog.orphanIndexes.size());
        assertFalse(catalog.isComplete());
    }

    @Test(expected = java.io.IOException.class)
    public void rejectsMissingDataDirectory() throws Exception {
        Path root = Files.createTempDirectory("mir2-catalog");
        new Mir2ResourceCatalog(new Mir2ResourcePaths(root.toFile())).scan();
    }
}
