package com.mir2.android.engine;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;

/**
 * Bounded legacy WIL/WIX reader. Supports the classic 8-bit palette and 16-bit
 * RGB565 layouts, both versioned headers, sparse offsets, and Delphi hot origins.
 */
public final class WilWixLibrary implements Mir2ImageLibrary {
    public static final int MAX_FRAMES = 100000;
    public static final int MAX_DIMENSION = 4096;
    public static final long MAX_PIXELS = 16L * 1024L * 1024L;
    private static final long MAX_INDEX_BYTES = 4L * MAX_FRAMES + 64L;

    private final RandomAccessFile imageFile;
    private final int[] palette;
    private final long[] offsets;
    private final int colorCount;
    private final int bitVersion;
    private final boolean delphiPaletted;
    private final long imageLength;
    private final long frameDataStart;
    private final long[] occupiedOffsets;
    private boolean closed;

    private WilWixLibrary(RandomAccessFile imageFile, int[] palette, long[] offsets,
                          int colorCount, int bitVersion, boolean delphiPaletted,
                          long imageLength, long frameDataStart) {
        this.imageFile = imageFile;
        this.palette = palette;
        this.offsets = offsets;
        this.colorCount = colorCount;
        this.bitVersion = bitVersion;
        this.delphiPaletted = delphiPaletted;
        this.imageLength = imageLength;
        this.frameDataStart = frameDataStart;
        int occupied = 0;
        for (long offset : offsets) if (offset != 0) occupied++;
        occupiedOffsets = new long[occupied];
        int cursor = 0;
        for (long offset : offsets) if (offset != 0) occupiedOffsets[cursor++] = offset;
        Arrays.sort(occupiedOffsets);
    }

    public static WilWixLibrary open(File wilFile, File wixFile) throws IOException {
        if (wilFile == null || wixFile == null) throw new IllegalArgumentException("WIL and WIX files are required");
        if (!wilFile.isFile() || !wixFile.isFile()) throw new IOException("WIL/WIX file pair is missing");
        long imageLength = wilFile.length();
        if (imageLength < 44L || wixFile.length() < 45L || wixFile.length() > MAX_INDEX_BYTES) {
            throw new IOException("WIL/WIX file size is outside supported bounds");
        }

        RandomAccessFile image = new RandomAccessFile(wilFile, "r");
        try {
            byte[] prefix = new byte[44];
            image.readFully(prefix);
            String magic = new String(prefix, 0, 5, java.nio.charset.StandardCharsets.US_ASCII);
            boolean iLib = "#ILIB".equals(magic);
            boolean compactHeader = "WMAGC".equals(magic);
            boolean delphiHeader = !iLib && !compactHeader && isDelphiTitle(prefix);
            // The proven Delphi client reader accepts the ordinary 41-byte
            // title layout without requiring a particular vendor string.
            // Keep the stricter Pascal-title test only for the palette variant;
            // unknown-but-well-formed titles still use the standard layout.

            int bitVersion;
            int imageCount;
            int colorCount;
            boolean delphiPaletted = delphiHeader;
            if (iLib) {
                image.seek(40L);
                int versionFlag = readInt(image);
                imageCount = readInt(image);
                colorCount = readInt(image);
                readInt(image); // paletteSize is informational in this variant.
                bitVersion = versionFlag == 0 ? 0 : 1;
            } else {
                image.seek(delphiHeader ? 44L : 5L + 36L);
                imageCount = readInt(image);
                colorCount = readInt(image);
                readInt(image); // paletteSize
                int versionFlag = readInt(image);
                if (versionFlag == 0) {
                    bitVersion = 1;
                    image.seek(image.getFilePointer() - 4L);
                } else {
                    bitVersion = 0;
                }
            }
            if (imageCount <= 0 || imageCount > MAX_FRAMES || colorCount < 0 || colorCount > 65536) {
                throw new IOException("Invalid WIL image count or color depth metadata");
            }

            byte[] paletteBytes = new byte[256 * 4];
            image.readFully(paletteBytes);
            int[] palette = new int[256];
            for (int i = 0; i < 256; i++) {
                int p = i * 4;
                int alpha = i == 0 ? 0 : 255;
                int red = paletteBytes[p + 2] & 0xff;
                int green = paletteBytes[p + 1] & 0xff;
                int blue = paletteBytes[p] & 0xff;
                palette[i] = (alpha << 24) | (red << 16) | (green << 8) | blue;
            }
            long frameDataStart = image.getFilePointer();
            long[] offsets = loadWix(wixFile, imageCount, bitVersion);
            long frameHeaderBytes = bitVersion == 0 ? 12L : 8L;
            for (long offset : offsets) {
                if (offset != 0 && (offset < frameDataStart || offset > imageLength - frameHeaderBytes)) {
                    throw new IOException("WIX contains a frame offset outside the WIL data region");
                }
            }
            return new WilWixLibrary(image, palette, offsets, colorCount, bitVersion,
                    delphiPaletted, imageLength, frameDataStart);
        } catch (Throwable error) {
            try { image.close(); } catch (IOException ignored) { }
            if (error instanceof IOException) throw (IOException) error;
            if (error instanceof RuntimeException) throw (RuntimeException) error;
            if (error instanceof Error) throw (Error) error;
            throw new IOException("Unable to open WIL/WIX library", error);
        }
    }

    private static boolean isDelphiTitle(byte[] prefix) {
        int length = prefix[0] & 0xff;
        if (length <= 0 || length > 40 || 1 + length > prefix.length) return false;
        // Compact WMAGC/WIMAG headers are handled before this method.
        // A Delphi ShortString title is identified by its bounded length byte,
        // not by a vendor-specific title value (custom clients commonly rename it).
        return true;
    }

    private static long[] loadWix(File wixFile, int expectedCount, int bitVersion) throws IOException {
        try (RandomAccessFile index = new RandomAccessFile(wixFile, "r")) {
            if (wixFile.length() < 44L) throw new IOException("WIX header is truncated");
            byte[] prefix = new byte[44];
            index.readFully(prefix);
            String magic = new String(prefix, 0, 5, java.nio.charset.StandardCharsets.US_ASCII);
            boolean iIndx = "#INDX".equals(magic);
            boolean compactHeader = "WIMAG".equals(magic);
            boolean delphiHeader = !iIndx && !compactHeader && isDelphiTitle(prefix);
            // As in the original client, non-magic WIX files use the 5+36
            // byte title followed by count/version and the offset table.

            if (iIndx) {
                index.seek(44L);
            } else {
                index.seek(delphiHeader ? 44L : 5L + 36L);
            }
            int count = readInt(index);
            if (!iIndx) {
                readInt(index); // Version slot is absent in the newer WIL/WIX profile.
                if (bitVersion == 1) index.seek(index.getFilePointer() - 4L);
            }
            if (count != expectedCount || count <= 0 || count > MAX_FRAMES
                    || index.getFilePointer() + (long) count * 4L > wixFile.length()) {
                throw new IOException("WIX image count or offset table length is invalid");
            }
            long[] offsets = new long[count];
            for (int i = 0; i < count; i++) offsets[i] = readUnsignedInt(index);
            return offsets;
        }
    }

    private static int readInt(RandomAccessFile file) throws IOException {
        byte[] value = new byte[4];
        file.readFully(value);
        return ByteBuffer.wrap(value).order(ByteOrder.LITTLE_ENDIAN).getInt();
    }

    private static long readUnsignedInt(RandomAccessFile file) throws IOException {
        byte[] value = new byte[4];
        file.readFully(value);
        return ByteBuffer.wrap(value).order(ByteOrder.LITTLE_ENDIAN).getInt() & 0xffffffffL;
    }

    public int frameCount() { return offsets.length; }

    @Override public synchronized WzlWzxLibrary.Frame readFrame(int frameIndex) throws IOException {
        ensureOpen();
        if (frameIndex < 0 || frameIndex >= offsets.length) {
            throw new IndexOutOfBoundsException("frame " + frameIndex);
        }
        long offset = offsets[frameIndex];
        if (offset == 0) return null;
        long boundary = nextFrameOffset(offset);
        if (offset < frameDataStart || offset > imageLength - 8L || offset + 8L > boundary) {
            throw new IOException("WIL frame header is outside file bounds: " + frameIndex);
        }

        byte[] header = new byte[8];
        imageFile.seek(offset);
        imageFile.readFully(header);
        ByteBuffer fields = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN);
        int width = fields.getShort();
        int height = fields.getShort();
        int hotX = fields.getShort();
        int hotY = fields.getShort();
        if (bitVersion == 0) {
            if (imageFile.getFilePointer() + 4L > boundary) throw new IOException("WIL frame flags are truncated");
            imageFile.seek(imageFile.getFilePointer() + 4L);
        }
        if (width <= 0 || height <= 0 || width > MAX_DIMENSION || height > MAX_DIMENSION
                || (long) width * height > MAX_PIXELS) {
            throw new IOException("Invalid WIL frame dimensions at index " + frameIndex);
        }

        int bitsPerPixel = delphiPaletted ? 8 : colorCount > 256 ? 16 : 8;
        long rowBytesLong = ((((long) width * bitsPerPixel) + 31L) / 32L) * 4L;
        long payloadBytesLong = rowBytesLong * height;
        long payloadOffset = imageFile.getFilePointer();
        if (payloadBytesLong > Integer.MAX_VALUE || payloadOffset + payloadBytesLong > boundary
                || payloadOffset + payloadBytesLong > imageLength) {
            throw new IOException("WIL frame pixel data is truncated or overlaps the next frame");
        }
        int rowBytes = (int) rowBytesLong;
        byte[] raw = new byte[(int) payloadBytesLong];
        imageFile.readFully(raw);
        int[] argb = new int[width * height];

        for (int y = 0; y < height; y++) {
            int sourceRow = (height - 1 - y) * rowBytes; // Delphi WIL rows are bottom-up.
            int destinationRow = y * width;
            for (int x = 0; x < width; x++) {
                int color;
                if (bitsPerPixel == 8) {
                    color = palette[raw[sourceRow + x] & 0xff];
                } else {
                    int pixel = (raw[sourceRow + x * 2] & 0xff)
                            | ((raw[sourceRow + x * 2 + 1] & 0xff) << 8);
                    if (pixel == 0) {
                        color = 0;
                    } else {
                        int red = ((pixel >> 11) & 0x1f) << 3;
                        int green = ((pixel >> 5) & 0x3f) << 2;
                        int blue = (pixel & 0x1f) << 3;
                        color = 0xff000000 | (red << 16) | (green << 8) | blue;
                    }
                }
                argb[destinationRow + x] = color;
            }
        }
        return new WzlWzxLibrary.Frame(frameIndex, width, height, hotX, hotY, argb);
    }

    private long nextFrameOffset(long offset) {
        int position = Arrays.binarySearch(occupiedOffsets, offset);
        int next = position + 1;
        while (next < occupiedOffsets.length && occupiedOffsets[next] <= offset) next++;
        return next < occupiedOffsets.length ? occupiedOffsets[next] : imageLength;
    }

    private void ensureOpen() throws IOException {
        if (closed) throw new IOException("WIL/WIX library is closed");
    }

    @Override public synchronized void close() throws IOException {
        if (closed) return;
        closed = true;
        imageFile.close();
    }
}
