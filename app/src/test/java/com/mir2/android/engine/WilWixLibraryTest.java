package com.mir2.android.engine;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.fail;

public class WilWixLibraryTest {
    private static final class PairFiles {
        final File wil;
        final File wix;
        PairFiles(File wil, File wix) { this.wil = wil; this.wix = wix; }
    }

    @Test public void decodesPalettedFramesForBothLegacyHeaderVersions() throws Exception {
        for (int bitVersion : new int[]{0, 1}) {
            PairFiles files = writePalettedPair(Files.createTempDirectory("wil-wix-v" + bitVersion),
                    bitVersion, false);
            try (WilWixLibrary library = WilWixLibrary.open(files.wil, files.wix)) {
                assertEquals(1, library.frameCount());
                WzlWzxLibrary.Frame frame = library.readFrame(0);
                assertNotNull(frame);
                assertEquals(2, frame.width);
                assertEquals(2, frame.height);
                assertEquals(5, frame.offsetX);
                assertEquals(-3, frame.offsetY);
                // Source rows are bottom-up and the WIL reader flips them to top-down.
                assertEquals(0xffff0000, frame.pixel(0, 0));
                assertEquals(0xff00ff00, frame.pixel(1, 0));
                assertEquals(0xff0000ff, frame.pixel(0, 1));
                assertEquals(0x00000000, frame.pixel(1, 1));
            }
        }
    }

    @Test public void decodesOriginalDelphiPascalTitleHeadersForBothVersions() throws Exception {
        for (int bitVersion : new int[]{0, 1}) {
            PairFiles files = writeDelphiPair(
                    Files.createTempDirectory("delphi-wil-v" + bitVersion), bitVersion);
            try (WilWixLibrary library = WilWixLibrary.open(files.wil, files.wix)) {
                assertEquals(1, library.frameCount());
                WzlWzxLibrary.Frame frame = library.readFrame(0);
                assertNotNull(frame);
                assertEquals(2, frame.width);
                assertEquals(2, frame.height);
                assertEquals(5, frame.offsetX);
                assertEquals(-3, frame.offsetY);
                assertEquals(0xffff0000, frame.pixel(0, 0));
                assertEquals(0xff00ff00, frame.pixel(1, 0));
                assertEquals(0xff0000ff, frame.pixel(0, 1));
                assertEquals(0x00000000, frame.pixel(1, 1));
            }
        }
    }

    @Test public void acceptsCustomDelphiPascalTitlesWithoutVendorName() throws Exception {
        for (int bitVersion : new int[]{0, 1}) {
            PairFiles files = writeDelphiPair(
                    Files.createTempDirectory("custom-delphi-wil-v" + bitVersion),
                    bitVersion, "Custom Mir2 Client");
            try (WilWixLibrary library = WilWixLibrary.open(files.wil, files.wix)) {
                WzlWzxLibrary.Frame frame = library.readFrame(0);
                assertNotNull(frame);
                assertEquals(2, frame.width);
                assertEquals(0xffff0000, frame.pixel(0, 0));
            }
        }
    }

    @Test public void routesCustomDelphiPascalTitleWzlWzxPairsToLegacyDecoder() throws Exception {
        for (int bitVersion : new int[]{0, 1}) {
            PairFiles legacy = writeDelphiPair(
                    Files.createTempDirectory("custom-delphi-wzl-v" + bitVersion),
                    bitVersion, "Custom Mir2 Client");
            Path directory = legacy.wil.toPath().getParent();
            Path wzl = directory.resolve("Custom.wzl");
            Path wzx = directory.resolve("Custom.wzx");
            Files.copy(legacy.wil.toPath(), wzl);
            Files.copy(legacy.wix.toPath(), wzx);
            try (WzlWzxLibrary library = WzlWzxLibrary.open(wzl.toFile(), wzx.toFile())) {
                WzlWzxLibrary.Frame frame = library.readFrame(0);
                assertNotNull(frame);
                assertEquals(2, frame.width);
                assertEquals(0xffff0000, frame.pixel(0, 0));
            }
        }
    }

    @Test public void supportsILibAndIndxHeaderVariants() throws Exception {
        for (int bitVersion : new int[]{0, 1}) {
            PairFiles files = writeILibPair(Files.createTempDirectory("ilib-wil-v" + bitVersion), bitVersion);
            try (WilWixLibrary library = WilWixLibrary.open(files.wil, files.wix)) {
                WzlWzxLibrary.Frame frame = library.readFrame(0);
                assertNotNull(frame);
                assertEquals(0xffff0000, frame.pixel(0, 0));
                assertEquals(5, frame.offsetX);
                assertEquals(-3, frame.offsetY);
            }
        }
    }

    @Test public void detectsClassicWilmagePayloadWhenStoredWithWzlWzxExtensions() throws Exception {
        PairFiles classic = writePalettedPair(Files.createTempDirectory("classic-wzl-wzx"), 1, false);
        Path directory = classic.wil.toPath().getParent();
        Path wzl = directory.resolve("ChrSel.wzl");
        Path wzx = directory.resolve("ChrSel.wzx");
        Files.copy(classic.wil.toPath(), wzl);
        Files.copy(classic.wix.toPath(), wzx);

        try (WzlWzxLibrary library = WzlWzxLibrary.open(wzl.toFile(), wzx.toFile())) {
            assertEquals(1, library.frameCount());
            WzlWzxLibrary.Frame frame = library.readFrame(0);
            assertNotNull(frame);
            assertEquals(2, frame.width);
            assertEquals(2, frame.height);
            assertEquals(5, frame.offsetX);
            assertEquals(-3, frame.offsetY);
            assertEquals(0xffff0000, frame.pixel(0, 0));
        }
    }

    @Test public void decodesSixteenBitRgb565Frames() throws Exception {
        Path directory = Files.createTempDirectory("wil-wix-565");
        PairFiles files = writeRgb565Pair(directory, 1);
        try (WilWixLibrary library = WilWixLibrary.open(files.wil, files.wix)) {
            WzlWzxLibrary.Frame frame = library.readFrame(0);
            assertNotNull(frame);
            assertEquals(1, frame.width);
            assertEquals(1, frame.height);
            assertEquals(0xfff80000, frame.pixel(0, 0));
        }
    }

    @Test public void preservesSparseEmptyFrames() throws Exception {
        PairFiles files = writePalettedPair(Files.createTempDirectory("wil-wix-sparse"), 0, true);
        try (WilWixLibrary library = WilWixLibrary.open(files.wil, files.wix)) {
            assertEquals(2, library.frameCount());
            assertNull(library.readFrame(0));
            assertNotNull(library.readFrame(1));
        }
    }

    @Test public void rejectsMismatchedIndexCountAndOutOfFileOffsets() throws Exception {
        Path directory = Files.createTempDirectory("wil-wix-invalid");
        PairFiles files = writePalettedPair(directory, 0, false);
        byte[] mismatch = buildWix(0, new int[]{1, 2});
        Files.write(files.wix.toPath(), mismatch);
        try {
            WilWixLibrary.open(files.wil, files.wix);
            fail("Expected WIX count mismatch");
        } catch (java.io.IOException expected) {
            // Expected.
        }

        for (int invalidOffset : new int[]{Integer.MAX_VALUE, -1}) {
            Files.write(files.wix.toPath(), buildWix(0, new int[]{invalidOffset}));
            try {
                WilWixLibrary.open(files.wil, files.wix);
                fail("Expected invalid unsigned WIX offset: " + invalidOffset);
            } catch (java.io.IOException expected) {
                // Expected.
            }
        }
    }

    @Test public void rejectsTruncatedFramePayloadInsteadOfReadingPastFileEnd() throws Exception {
        PairFiles files = writePalettedPair(Files.createTempDirectory("wil-wix-truncated"), 1, false);
        byte[] image = Files.readAllBytes(files.wil.toPath());
        Files.write(files.wil.toPath(), java.util.Arrays.copyOf(image, image.length - 1));
        try (WilWixLibrary library = WilWixLibrary.open(files.wil, files.wix)) {
            library.readFrame(0);
            fail("Expected truncated WIL frame payload");
        } catch (java.io.IOException expected) {
            // Expected: payload length is checked against the actual image file boundary.
        }
    }

    @Test public void assetStoreFallsBackFromManifestWzlNameToLegacyWilPair() throws Exception {
        Path root = Files.createTempDirectory("mir2-wil-fallback");
        Path data = Files.createDirectories(root.resolve("data"));
        Files.createDirectories(root.resolve("map"));
        Files.createDirectories(root.resolve("wav"));
        writePalettedPair(data, 1, false, "Legacy");
        Mir2ResourcePaths paths = new Mir2ResourcePaths(root.toFile());
        try (Mir2AssetStore store = new Mir2AssetStore(paths, 2, 8)) {
            WzlWzxLibrary.Frame frame = store.readFrame("Legacy.wzl", 0);
            assertNotNull(frame);
            assertEquals(0xffff0000, frame.pixel(0, 0));
        }
    }

    private static PairFiles writePalettedPair(Path directory, int bitVersion, boolean sparse) throws Exception {
        return writePalettedPair(directory, bitVersion, sparse, "test");
    }

    private static PairFiles writePalettedPair(Path directory, int bitVersion, boolean sparse, String base)
            throws Exception {
        ByteArrayOutputStream wil = new ByteArrayOutputStream();
        wil.write("WMAGC".getBytes(StandardCharsets.US_ASCII));
        wil.write(new byte[36]);
        writeInt(wil, sparse ? 2 : 1);
        writeInt(wil, 256);
        writeInt(wil, 1024);
        byte[] palette = new byte[1024];
        setPalette(palette, 1, 0, 0, 255);
        setPalette(palette, 2, 0, 255, 0);
        setPalette(palette, 3, 255, 0, 0);
        if (bitVersion == 0) {
            writeInt(wil, 1);
            wil.write(palette);
        } else {
            writeInt(wil, 0);
            wil.write(palette, 4, palette.length - 4);
        }

        int firstFrameOffset = 0;
        if (sparse) {
            firstFrameOffset = wil.size();
            writeFrameHeader(wil, 2, 2, 5, -3, bitVersion);
            // Two DWORD-aligned rows in bottom-up order.
            wil.write(new byte[]{3, 0, 0, 0, 1, 2, 0, 0});
        } else {
            firstFrameOffset = wil.size();
            writeFrameHeader(wil, 2, 2, 5, -3, bitVersion);
            wil.write(new byte[]{3, 0, 0, 0, 1, 2, 0, 0});
        }
        int[] offsets = sparse ? new int[]{0, firstFrameOffset} : new int[]{firstFrameOffset};
        File wilFile = directory.resolve(base + ".wil").toFile();
        File wixFile = directory.resolve(base + ".wix").toFile();
        Files.write(wilFile.toPath(), wil.toByteArray());
        Files.write(wixFile.toPath(), buildWix(bitVersion, offsets));
        return new PairFiles(wilFile, wixFile);
    }

    private static PairFiles writeILibPair(Path directory, int bitVersion) throws Exception {
        ByteArrayOutputStream wil = new ByteArrayOutputStream();
        wil.write("#ILIB".getBytes(StandardCharsets.US_ASCII));
        wil.write(new byte[35]); // version flag begins at byte 40.
        writeInt(wil, bitVersion == 0 ? 0 : 1);
        writeInt(wil, 1);
        writeInt(wil, 256);
        writeInt(wil, 1024);
        byte[] palette = new byte[1024];
        setPalette(palette, 1, 0, 0, 255);
        wil.write(palette);
        int frameOffset = wil.size();
        writeFrameHeader(wil, 2, 2, 5, -3, bitVersion);
        wil.write(new byte[]{3, 0, 0, 0, 1, 2, 0, 0});

        ByteArrayOutputStream wix = new ByteArrayOutputStream();
        wix.write("#INDX".getBytes(StandardCharsets.US_ASCII));
        wix.write(new byte[39]); // index count begins at byte 44.
        writeInt(wix, 1);
        writeInt(wix, frameOffset);

        File wilFile = directory.resolve("ilib.wil").toFile();
        File wixFile = directory.resolve("ilib.wix").toFile();
        Files.write(wilFile.toPath(), wil.toByteArray());
        Files.write(wixFile.toPath(), wix.toByteArray());
        return new PairFiles(wilFile, wixFile);
    }

    private static PairFiles writeDelphiPair(Path directory, int bitVersion) throws Exception {
        return writeDelphiPair(directory, bitVersion, "WEMADE Entertainment inc.");
    }

    private static PairFiles writeDelphiPair(Path directory, int bitVersion, String title) throws Exception {
        ByteArrayOutputStream wil = new ByteArrayOutputStream();
        writePascalTitle(wil, title);
        writeInt(wil, 1);
        writeInt(wil, 256);
        writeInt(wil, 1024);
        if (bitVersion == 0) writeInt(wil, 1); // Old Delphi header includes VerFlag.
        byte[] palette = new byte[1024];
        setPalette(palette, 1, 0, 0, 255);
        setPalette(palette, 2, 0, 255, 0);
        setPalette(palette, 3, 255, 0, 0);
        wil.write(palette);
        int frameOffset = wil.size();
        writeFrameHeader(wil, 2, 2, 5, -3, bitVersion);
        wil.write(new byte[]{3, 0, 0, 0, 1, 2, 0, 0});

        ByteArrayOutputStream wix = new ByteArrayOutputStream();
        writePascalTitle(wix, title);
        writeInt(wix, 1);
        if (bitVersion == 0) writeInt(wix, 1); // Old Delphi index header includes VerFlag.
        writeInt(wix, frameOffset);

        File wilFile = directory.resolve("Delphi.wil").toFile();
        File wixFile = directory.resolve("Delphi.wix").toFile();
        Files.write(wilFile.toPath(), wil.toByteArray());
        Files.write(wixFile.toPath(), wix.toByteArray());
        return new PairFiles(wilFile, wixFile);
    }

    private static void writePascalTitle(ByteArrayOutputStream out, String title) {
        byte[] bytes = title.getBytes(StandardCharsets.US_ASCII);
        if (bytes.length > 40) throw new IllegalArgumentException("Delphi shortstring title is too long");
        out.write(bytes.length);
        out.write(bytes, 0, bytes.length);
        for (int i = bytes.length; i < 40; i++) out.write(0);
        out.write(0); out.write(0); out.write(0); // Delphi record alignment to DWORD at byte 44.
    }

    private static PairFiles writeRgb565Pair(Path directory, int bitVersion) throws Exception {
        ByteArrayOutputStream wil = new ByteArrayOutputStream();
        wil.write("WMAGC".getBytes(StandardCharsets.US_ASCII));
        wil.write(new byte[36]);
        writeInt(wil, 1);
        writeInt(wil, 257);
        writeInt(wil, 1024);
        byte[] palette = new byte[1024];
        if (bitVersion == 0) {
            writeInt(wil, 1);
            wil.write(palette);
        } else {
            writeInt(wil, 0);
            wil.write(palette, 4, palette.length - 4);
        }
        int frameOffset = wil.size();
        writeFrameHeader(wil, 1, 1, 0, 0, bitVersion);
        wil.write(new byte[]{0x00, (byte) 0xf8, 0, 0}); // RGB565 red, DWORD row padding.
        File wilFile = directory.resolve("rgb565.wil").toFile();
        File wixFile = directory.resolve("rgb565.wix").toFile();
        Files.write(wilFile.toPath(), wil.toByteArray());
        Files.write(wixFile.toPath(), buildWix(bitVersion, new int[]{frameOffset}));
        return new PairFiles(wilFile, wixFile);
    }

    private static void writeFrameHeader(ByteArrayOutputStream out, int width, int height,
                                         int hotX, int hotY, int bitVersion) throws Exception {
        writeShort(out, width);
        writeShort(out, height);
        writeShort(out, hotX);
        writeShort(out, hotY);
        if (bitVersion == 0) writeInt(out, 0);
    }

    private static byte[] buildWix(int bitVersion, int[] offsets) throws Exception {
        ByteArrayOutputStream wix = new ByteArrayOutputStream();
        wix.write("WIMAG".getBytes(StandardCharsets.US_ASCII));
        wix.write(new byte[36]);
        writeInt(wix, offsets.length);
        if (bitVersion == 0) writeInt(wix, 1);
        for (int offset : offsets) writeInt(wix, offset);
        return wix.toByteArray();
    }

    private static void setPalette(byte[] palette, int index, int blue, int green, int red) {
        int offset = index * 4;
        palette[offset] = (byte) blue;
        palette[offset + 1] = (byte) green;
        palette[offset + 2] = (byte) red;
    }

    private static void writeShort(ByteArrayOutputStream out, int value) {
        out.write(value & 0xff);
        out.write((value >>> 8) & 0xff);
    }

    private static void writeInt(ByteArrayOutputStream out, int value) {
        out.write(value & 0xff);
        out.write((value >>> 8) & 0xff);
        out.write((value >>> 16) & 0xff);
        out.write((value >>> 24) & 0xff);
    }
}
