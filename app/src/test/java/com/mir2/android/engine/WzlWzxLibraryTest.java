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
        image.putInt(compressed ? payload.length : payload.length).put(payload);
        Files.write(root.resolve("test.wzl"), wzl);

        ByteBuffer index = ByteBuffer.allocate(52).order(ByteOrder.LITTLE_ENDIAN);
        index.put("WZL test index".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        index.position(44);
        index.putInt(1).putInt(64);
        Files.write(root.resolve("test.wzx"), index.array());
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
        // First scanline in the file is the bottom red pixel; second is the top green pixel.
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
        index.position(44).putInt(1).putInt(0);
        Files.write(root.resolve("test.wzx"), index.array());
        try (WzlWzxLibrary library = WzlWzxLibrary.open(root.resolve("test.wzl").toFile(),
                root.resolve("test.wzx").toFile())) {
            assertNull(library.readFrame(0));
        }
    }

    @Test(expected = java.io.IOException.class)
    public void rejectsMismatchedWzlAndWzxCounts() throws Exception {
        Path root = Files.createTempDirectory("wzl-count");
        byte[] wzl = new byte[64];
        ByteBuffer.wrap(wzl).order(ByteOrder.LITTLE_ENDIAN).putInt(44, 2);
        Files.write(root.resolve("test.wzl"), wzl);
        ByteBuffer index = ByteBuffer.allocate(52).order(ByteOrder.LITTLE_ENDIAN);
        index.position(44).putInt(1).putInt(0);
        Files.write(root.resolve("test.wzx"), index.array());
        WzlWzxLibrary.open(root.resolve("test.wzl").toFile(), root.resolve("test.wzx").toFile());
    }
}
