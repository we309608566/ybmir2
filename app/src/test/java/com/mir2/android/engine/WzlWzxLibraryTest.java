package com.mir2.android.engine;

import org.junit.Test;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.Deflater;
import static org.junit.Assert.*;

public class WzlWzxLibraryTest {
    private static byte[] zlib(byte[] raw) {
        Deflater deflater = new Deflater();
        deflater.setInput(raw);
        deflater.finish();
        byte[] buffer = new byte[raw.length + 128];
        int size = deflater.deflate(buffer);
        deflater.end();
        return java.util.Arrays.copyOf(buffer, size);
    }

    private static void writeLibrary(Path root, int depth, int width, int height,
                                     int ox, int oy, byte[] payload, boolean compressed) throws Exception {
        byte[] wzl = new byte[64 + 16 + payload.length];
        ByteBuffer image = ByteBuffer.wrap(wzl).order(ByteOrder.LITTLE_ENDIAN);
        image.putInt(44, 1);
        image.position(64);
        image.put((byte) depth).put((byte) (compressed ? 1 : 0)).putShort((short) 0);
        image.putShort((short) width).putShort((short) height);
        image.putShort((short) ox).putShort((short) oy);
        image.putInt(payload.length).put(payload);
        Files.write(root.resolve("test.wzl"), wzl);

        ByteBuffer index = ByteBuffer.allocate(52).order(ByteOrder.LITTLE_ENDIAN);
        index.put("WZL test index".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        index.position(44);
        index.putInt(1);
        index.putInt(64);
        Files.write(root.resolve("test.wzx"), index.array());
    }



    @Test public void findsFrameBoundariesWhenWzxOffsetsAreNotSorted() throws Exception {
        Path root = Files.createTempDirectory("wzl-unsorted-index");
        byte[] wzl = new byte[64 + 19 + 19];
        ByteBuffer image = ByteBuffer.wrap(wzl).order(ByteOrder.LITTLE_ENDIAN);
        image.putInt(44, 2);
        image.position(64);
        image.put((byte) 6).put((byte) 0).putShort((short) 0);
        image.putShort((short) 1).putShort((short) 1);
        image.putShort((short) 0).putShort((short) 0);
        image.putInt(3).put(new byte[]{1, 2, 3});
        image.position(83);
        image.put((byte) 6).put((byte) 0).putShort((short) 0);
        image.putShort((short) 1).putShort((short) 1);
        image.putShort((short) 0).putShort((short) 0);
        image.putInt(3).put(new byte[]{4, 5, 6});
        Files.write(root.resolve("test.wzl"), wzl);

        ByteBuffer index = ByteBuffer.allocate(56).order(ByteOrder.LITTLE_ENDIAN);
        index.position(44);
        index.putInt(2).putInt(83).putInt(64); // deliberately reversed
        Files.write(root.resolve("test.wzx"), index.array());

        try (WzlWzxLibrary library = WzlWzxLibrary.open(root.resolve("test.wzl").toFile(),
                root.resolve("test.wzx").toFile())) {
            assertEquals(0xff030201, library.readFrame(1).pixel(0, 0));
            assertEquals(0xff060504, library.readFrame(0).pixel(0, 0));
        }
    }

    @Test public void rejectsFramePayloadThatWouldReadIntoNextIndexedFrame() throws Exception {
        Path root = Files.createTempDirectory("wzl-overlap");
        byte[] wzl = new byte[128];
        ByteBuffer image = ByteBuffer.wrap(wzl).order(ByteOrder.LITTLE_ENDIAN);
        image.putInt(44, 2);
        image.position(64);
        image.put((byte) 6).put((byte) 0).putShort((short) 0);
        image.putShort((short) 4).putShort((short) 4);
        image.putShort((short) 0).putShort((short) 0);
        image.putInt(0); // Legacy uncompressed frames may omit dataSize.
        image.position(96); // Second indexed frame starts before the first frame's 48-byte pixel block ends.
        image.put((byte) 6).put((byte) 0).putShort((short) 0);
        image.putShort((short) 1).putShort((short) 1);
        image.putShort((short) 0).putShort((short) 0);
        image.putInt(3).put(new byte[]{1, 2, 3});
        Files.write(root.resolve("test.wzl"), wzl);

        ByteBuffer index = ByteBuffer.allocate(56).order(ByteOrder.LITTLE_ENDIAN);
        index.position(44);
        index.putInt(2).putInt(64).putInt(96);
        Files.write(root.resolve("test.wzx"), index.array());

        try (WzlWzxLibrary library = WzlWzxLibrary.open(root.resolve("test.wzl").toFile(),
                root.resolve("test.wzx").toFile())) {
            try {
                library.readFrame(0);
                fail("frame payload must not consume bytes belonging to the next indexed frame");
            } catch (java.io.IOException expected) {
                assertTrue(expected.getMessage().contains("overlaps"));
            }
        }
    }


    @Test public void rejectsCompressedPayloadThatExpandsBeyondFrameDimensions() throws Exception {
        Path root = Files.createTempDirectory("wzl-inflate-overflow");
        byte[] oversized = zlib(new byte[]{1, 2, 3, 4, 5, 6});
        writeLibrary(root, 6, 1, 1, 0, 0, oversized, true);
        try (WzlWzxLibrary library = WzlWzxLibrary.open(root.resolve("test.wzl").toFile(),
                root.resolve("test.wzx").toFile())) {
            try {
                library.readFrame(0);
                fail("decompressed payload must match the declared frame dimensions");
            } catch (java.io.IOException expected) {
                assertTrue(expected.getMessage().contains("exceeds"));
            }
        }
    }

    @Test public void rejectsTruncatedCompressedPayload() throws Exception {
        Path root = Files.createTempDirectory("wzl-inflate-truncated");
        byte[] packed = zlib(new byte[]{1, 2, 3});
        packed = java.util.Arrays.copyOf(packed, packed.length - 2);
        writeLibrary(root, 6, 1, 1, 0, 0, packed, true);
        try (WzlWzxLibrary library = WzlWzxLibrary.open(root.resolve("test.wzl").toFile(),
                root.resolve("test.wzx").toFile())) {
            try {
                library.readFrame(0);
                fail("truncated zlib payload must be rejected");
            } catch (java.io.IOException expected) {
                assertTrue(expected.getMessage().contains("invalid"));
            }
        }
    }

    @Test public void decodesCompressedRgb565AndPreservesFrameOrigin() throws Exception {
        Path root = Files.createTempDirectory("wzl565");
        byte[] raw = new byte[]{0x00, (byte) 0xf8, (byte) 0xe0, 0x07};
        writeLibrary(root, 5, 2, 1, -7, 11, zlib(raw), true);
        try (WzlWzxLibrary library = WzlWzxLibrary.open(root.resolve("test.wzl").toFile(),
                root.resolve("test.wzx").toFile())) {
            WzlWzxLibrary.Frame frame = library.readFrame(0);
            assertEquals(2, frame.width);
            assertEquals(1, frame.height);
            assertEquals(-7, frame.offsetX);
            assertEquals(11, frame.offsetY);
            assertEquals(0xffff0000, frame.pixel(0, 0));
            assertEquals(0xff00ff00, frame.pixel(1, 0));
        }
    }

    @Test public void decodesUncompressedBgr888() throws Exception {
        Path root = Files.createTempDirectory("wzl888");
        writeLibrary(root, 6, 1, 1, 2, -3, new byte[]{3, 2, 1}, false);
        try (WzlWzxLibrary library = WzlWzxLibrary.open(root.resolve("test.wzl").toFile(),
                root.resolve("test.wzx").toFile())) {
            assertEquals(0xff010203, library.readFrame(0).pixel(0, 0));
        }
    }

    @Test public void convertsBottomUpRowsToTopDownFramePixels() throws Exception {
        Path root = Files.createTempDirectory("wzl-rows");
        writeLibrary(root, 6, 1, 2, 0, 0,
                new byte[]{0, 0, (byte) 255, 0, (byte) 255, 0}, false);
        try (WzlWzxLibrary library = WzlWzxLibrary.open(root.resolve("test.wzl").toFile(),
                root.resolve("test.wzx").toFile())) {
            WzlWzxLibrary.Frame frame = library.readFrame(0);
            assertEquals(0xff00ff00, frame.pixel(0, 0));
            assertEquals(0xffff0000, frame.pixel(0, 1));
        }
    }

    @Test public void decodesCompressedBgraAndAlpha() throws Exception {
        Path root = Files.createTempDirectory("wzlbgra");
        writeLibrary(root, 7, 1, 1, 0, 0, zlib(new byte[]{30, 20, 10, (byte) 128}), true);
        try (WzlWzxLibrary library = WzlWzxLibrary.open(root.resolve("test.wzl").toFile(),
                root.resolve("test.wzx").toFile())) {
            assertEquals(0x800a141e, library.readFrame(0).pixel(0, 0));
        }
    }

    @Test public void zeroOffsetRepresentsEmptyFrame() throws Exception {
        Path root = Files.createTempDirectory("wzl-empty");
        byte[] wzl = new byte[64];
        ByteBuffer.wrap(wzl).order(ByteOrder.LITTLE_ENDIAN).putInt(44, 1);
        Files.write(root.resolve("test.wzl"), wzl);
        ByteBuffer index = ByteBuffer.allocate(52).order(ByteOrder.LITTLE_ENDIAN);
        index.position(44);
        index.putInt(1);
        index.putInt(0);
        Files.write(root.resolve("test.wzx"), index.array());
        try (WzlWzxLibrary library = WzlWzxLibrary.open(root.resolve("test.wzl").toFile(),
                root.resolve("test.wzx").toFile())) {
            assertNull(library.readFrame(0));
        }
    }

    @Test public void usesValidatedWzxFrameCountWhenWzlHeaderMetadataDiffers() throws Exception {
        Path root = Files.createTempDirectory("wzl-count-variant");
        byte[] wzl = new byte[64];
        // This DWORD is deliberately not the WZX frame count. Header metadata
        // at this location is not a safe cross-build compatibility gate.
        ByteBuffer.wrap(wzl).order(ByteOrder.LITTLE_ENDIAN).putInt(44, 0x12345678);
        Files.write(root.resolve("test.wzl"), wzl);
        ByteBuffer index = ByteBuffer.allocate(52).order(ByteOrder.LITTLE_ENDIAN);
        index.position(44);
        index.putInt(1);
        index.putInt(0);
        Files.write(root.resolve("test.wzx"), index.array());
        try (WzlWzxLibrary library = WzlWzxLibrary.open(root.resolve("test.wzl").toFile(),
                root.resolve("test.wzx").toFile())) {
            assertEquals(1, library.frameCount());
            assertNull(library.readFrame(0));
        }
    }

    @Test public void decodesPlainTitleClassicPayloadWhenStoredAsWzlWzx() throws Exception {
        Path root = Files.createTempDirectory("wzl-plain-title-legacy");
        byte[] wzl = new byte[1077 + 8 + 4];
        byte[] title = "Mir2 original client resource title".getBytes(
                java.nio.charset.StandardCharsets.US_ASCII);
        System.arraycopy(title, 0, wzl, 0, Math.min(41, title.length));
        ByteBuffer image = ByteBuffer.wrap(wzl).order(ByteOrder.LITTLE_ENDIAN);
        image.putInt(41, 1);       // image count in the classic 5+36 title layout
        image.putInt(45, 256);     // 8-bit palette
        image.putInt(49, 1024);    // palette byte count
        image.putInt(53, 0);       // classic bit version with no per-frame flags
        wzl[57] = 3;               // palette[1] B (palette starts at byte 53)
        wzl[58] = 2;               // palette[1] G
        wzl[59] = 1;               // palette[1] R
        image.position(1077);
        image.putShort((short) 1).putShort((short) 1);
        image.putShort((short) -2).putShort((short) 7);
        image.put((byte) 1).put((byte) 0).put((byte) 0).put((byte) 0);
        Files.write(root.resolve("ChrSel.wzl"), wzl);

        ByteBuffer index = ByteBuffer.allocate(49).order(ByteOrder.LITTLE_ENDIAN);
        index.put("Mir2 original index title".getBytes(
                java.nio.charset.StandardCharsets.US_ASCII));
        index.position(41);
        index.putInt(1).putInt(1077); // bit-version 1: first offset starts at byte 45
        Files.write(root.resolve("ChrSel.wzx"), index.array());

        try (WzlWzxLibrary library = WzlWzxLibrary.open(
                root.resolve("ChrSel.wzl").toFile(), root.resolve("ChrSel.wzx").toFile())) {
            WzlWzxLibrary.Frame frame = library.readFrame(0);
            assertEquals(1, frame.width);
            assertEquals(1, frame.height);
            assertEquals(-2, frame.offsetX);
            assertEquals(7, frame.offsetY);
            assertEquals(0xff010203, frame.pixel(0, 0));
        }
    }

}
