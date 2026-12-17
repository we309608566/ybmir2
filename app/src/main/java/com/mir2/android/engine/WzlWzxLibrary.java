package com.mir2.android.engine;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

/**
 * Bounded reader for the WZL frame container paired with its WZX offset index.
 * Pixel decoding is platform-neutral; Android Bitmap creation belongs in the render adapter.
 */
public final class WzlWzxLibrary implements Mir2ImageLibrary {
    public static final int WZL_HEADER_BYTES = 64;
    public static final int FRAME_HEADER_BYTES = 16;
    public static final int MAX_DIMENSION = 8192;
    public static final long MAX_PIXELS = 16L * 1024L * 1024L;
    private static final long MAX_INDEX_BYTES = 64L * 1024L * 1024L;
    private static final int MAX_COMPRESSED_OVERHEAD = 1024 * 1024;

    private final RandomAccessFile imageFile;
    private final WilWixIndexReader.Index index;
    private final WilWixLibrary legacyCompatibleLibrary;
    private final long imageLength;
    // Sorted once at open: readFrame is on the render path and must not clone/scan the full index.
    private final long[] occupiedFrameOffsets;
    private boolean closed;

    private WzlWzxLibrary(RandomAccessFile imageFile, WilWixIndexReader.Index index, long imageLength) {
        this.imageFile = imageFile;
        this.index = index;
        this.legacyCompatibleLibrary = null;
        this.imageLength = imageLength;
        long[] positions = index.positions();
        int occupied = 0;
        for (long position : positions) if (position != 0) occupied++;
        this.occupiedFrameOffsets = new long[occupied];
        int cursor = 0;
        for (long position : positions) if (position != 0) this.occupiedFrameOffsets[cursor++] = position;
        Arrays.sort(this.occupiedFrameOffsets);
    }

    private WzlWzxLibrary(WilWixLibrary legacyCompatibleLibrary) {
        this.imageFile = null;
        this.index = null;
        this.legacyCompatibleLibrary = legacyCompatibleLibrary;
        this.imageLength = 0;
        this.occupiedFrameOffsets = new long[0];
    }

    public static WzlWzxLibrary open(File wzlFile, File wzxFile) throws IOException {
        if (wzlFile == null || wzxFile == null) throw new IllegalArgumentException("WZL and WZX files are required");
        if (!wzlFile.isFile() || !wzxFile.isFile()) throw new IOException("WZL/WZX file pair is missing");

        // A large set of official Mir2 WZL archives keeps the classic WIL
        // image payload layout and changes only the archive/index extensions.
        // Detect that profile by the paired file signatures, not by extension.
        if (hasClassicImageSignature(wzlFile) && hasClassicIndexSignature(wzxFile)) {
            return new WzlWzxLibrary(WilWixLibrary.open(wzlFile, wzxFile));
        }

        long length = wzlFile.length();
        if (length < WZL_HEADER_BYTES) throw new IOException("WZL header is truncated");
        if (wzxFile.length() < WilWixIndexReader.HEADER_BYTES || wzxFile.length() > MAX_INDEX_BYTES) {
            throw new IOException("WZX index size is outside supported bounds");
        }

        byte[] indexBytes = readBoundedFile(wzxFile);
        final WilWixIndexReader.Index parsedIndex;
        try {
            parsedIndex = WilWixIndexReader.parse(indexBytes, length);
        } catch (IllegalArgumentException e) {
            throw new IOException("Invalid WZX index: " + e.getMessage(), e);
        }

        RandomAccessFile image = new RandomAccessFile(wzlFile, "r");
        try {
            // The WZX table is the authoritative frame directory. WZL header
            // metadata differs between client builds; treating the DWORD at
            // byte 44 as a mandatory frame count rejects otherwise valid pairs.
            // The index parser and every frame read still enforce file bounds.
            byte[] header = new byte[WZL_HEADER_BYTES];
            image.readFully(header);
            return new WzlWzxLibrary(image, parsedIndex, length);
        } catch (Throwable error) {
            try { image.close(); } catch (IOException ignored) { }
            if (error instanceof IOException) throw (IOException) error;
            if (error instanceof RuntimeException) throw (RuntimeException) error;
            throw new IOException("Unable to open WZL/WZX library", error);
        }
    }

    private static byte[] readBoundedFile(File file) throws IOException {
        long fileLength = file.length();
        if (fileLength < WilWixIndexReader.HEADER_BYTES || fileLength > MAX_INDEX_BYTES) {
            throw new IOException("WZX index size is outside supported bounds");
        }
        byte[] data = new byte[(int) fileLength];
        try (FileInputStream input = new FileInputStream(file)) {
            int offset = 0;
            while (offset < data.length) {
                int count = input.read(data, offset, data.length - offset);
                if (count < 0) throw new IOException("WZX index was truncated while reading");
                if (count == 0) continue;
                offset += count;
            }
        }
        return data;
    }

    public int frameCount() {
        return legacyCompatibleLibrary != null ? legacyCompatibleLibrary.frameCount() : index.size();
    }

    private static boolean hasClassicImageSignature(File file) throws IOException {
        byte[] prefix = readPrefix(file, 57);
        String firstFive = new String(prefix, 0, Math.min(5, prefix.length),
                java.nio.charset.StandardCharsets.US_ASCII);
        if ("#ILIB".equals(firstFive) || "WMAGC".equals(firstFive)) return true;
        if (isDelphiPascalTitle(prefix)) return true;

        // The original Delphi client also accepts a plain 5+36 byte title.
        // Its metadata starts at byte 41 (count, colors, palette size, version),
        // followed by the 1024-byte palette. Only route to that decoder when
        // the complete legacy header/palette and sane metadata are present.
        if (prefix.length < 57 || file.length() < 1077L) return false;
        ByteBuffer fields = ByteBuffer.wrap(prefix).order(ByteOrder.LITTLE_ENDIAN);
        int count = fields.getInt(41);
        int colors = fields.getInt(45);
        int paletteSize = fields.getInt(49);
        int version = fields.getInt(53);
        return count > 0 && count <= WilWixLibrary.MAX_FRAMES
                && colors >= 0 && colors <= 65536
                && paletteSize >= 0 && paletteSize <= 4096
                && (version == 0 || version == 1);
    }

    private static boolean hasClassicIndexSignature(File file) throws IOException {
        byte[] prefix = readPrefix(file, 49);
        String firstFive = new String(prefix, 0, Math.min(5, prefix.length),
                java.nio.charset.StandardCharsets.US_ASCII);
        if ("#INDX".equals(firstFive) || "WIMAG".equals(firstFive)) return true;
        if (isWemaDEPascalTitle(prefix)) return true;

        // Plain-title legacy WIX stores count/version at 41/45 and offsets at
        // 49. Require an exact offset-table length before selecting this path.
        if (prefix.length < 49) return false;
        ByteBuffer fields = ByteBuffer.wrap(prefix).order(ByteOrder.LITTLE_ENDIAN);
        int count = fields.getInt(41);
        if (count <= 0 || count > WilWixLibrary.MAX_FRAMES) return false;
        // Depending on the paired image bit-version, the legacy reader starts
        // the offset table at 45 or 49. The DWORD at 45 is an offset in the
        // former profile, not a version field, so validate both exact lengths.
        long compactLength = 45L + (long) count * 4L;
        long versionedLength = 49L + (long) count * 4L;
        return file.length() == compactLength || file.length() == versionedLength;
    }

    private static byte[] readPrefix(File file, int maximum) throws IOException {
        try (FileInputStream input = new FileInputStream(file)) {
            byte[] bytes = new byte[maximum];
            int count = 0;
            while (count < bytes.length) {
                int read = input.read(bytes, count, bytes.length - count);
                if (read < 0) break;
                if (read == 0) continue;
                count += read;
            }
            return count == bytes.length ? bytes : Arrays.copyOf(bytes, count);
        }
    }

    private static boolean isDelphiPascalTitle(byte[] prefix) {
        if (prefix.length < 44) return false;
        int length = prefix[0] & 0xff;
        if (length <= 0 || length > 40 || length + 1 > prefix.length) return false;
        // Delphi ShortString title plus zero padding/alignment occupies 44 bytes.
        for (int i = 1 + length; i < 44; i++) {
            if (prefix[i] != 0) return false;
        }
        for (int i = 1; i <= length; i++) {
            int value = prefix[i] & 0xff;
            if (value < 0x20 || value > 0x7e) return false;
        }
        return true;
    }

    /** Returns null for a zero-offset (empty) frame. */
    public synchronized Frame readFrame(int frameIndex) throws IOException {
        ensureOpen();
        if (legacyCompatibleLibrary != null) return legacyCompatibleLibrary.readFrame(frameIndex);
        if (frameIndex < 0 || frameIndex >= index.size()) throw new IndexOutOfBoundsException("frame " + frameIndex);
        long offset = index.position(frameIndex);
        if (offset == 0) return null;
        long frameBoundary = nextFrameOffset(offset);
        if (offset < WZL_HEADER_BYTES || offset > imageLength - FRAME_HEADER_BYTES
                || offset + FRAME_HEADER_BYTES > frameBoundary) {
            throw new IOException("WZL frame header is outside file bounds: " + frameIndex);
        }

        byte[] header = new byte[FRAME_HEADER_BYTES];
        imageFile.seek(offset);
        imageFile.readFully(header);
        ByteBuffer fields = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN);
        int bitDepth = fields.get() & 0xff;
        int compressed = fields.get() & 0xff;
        fields.getShort();
        int width = fields.getShort();
        int height = fields.getShort();
        int offsetX = fields.getShort();
        int offsetY = fields.getShort();
        int dataSize = fields.getInt();

        if (compressed != 0 && compressed != 1) throw new IOException("Unsupported WZL compression flag: " + compressed);
        if (width <= 0 || height <= 0 || width > MAX_DIMENSION || height > MAX_DIMENSION
                || (long) width * height > MAX_PIXELS) {
            throw new IOException("Invalid WZL frame dimensions at index " + frameIndex);
        }
        int bytesPerPixel = bytesPerPixel(bitDepth);
        long expectedLong = (long) width * height * bytesPerPixel;
        if (expectedLong > Integer.MAX_VALUE) throw new IOException("WZL frame is too large");
        int expectedBytes = (int) expectedLong;

        long payloadOffset = offset + FRAME_HEADER_BYTES;
        if (dataSize < 0 || (dataSize > 0
                && (payloadOffset + dataSize > imageLength || payloadOffset + dataSize > frameBoundary))) {
            throw new IOException("WZL frame payload overlaps the next frame or exceeds file bounds: " + frameIndex);
        }

        byte[] pixels;
        if (compressed == 1) {
            if (dataSize == 0) throw new IOException("Compressed WZL frame has no payload");
            if ((long) dataSize > (long) expectedBytes + MAX_COMPRESSED_OVERHEAD) {
                throw new IOException("Compressed WZL frame payload exceeds supported bounds");
            }
            byte[] packed = new byte[dataSize];
            imageFile.seek(payloadOffset);
            imageFile.readFully(packed);
            pixels = inflateExact(packed, expectedBytes);
        } else {
            if (dataSize != 0 && dataSize != expectedBytes) {
                throw new IOException("Uncompressed WZL frame size does not match dimensions");
            }
            if (payloadOffset + expectedBytes > imageLength || payloadOffset + expectedBytes > frameBoundary) {
                throw new IOException("Uncompressed WZL frame payload is truncated or overlaps the next frame");
            }
            pixels = new byte[expectedBytes];
            imageFile.seek(payloadOffset);
            imageFile.readFully(pixels);
        }

        return new Frame(frameIndex, width, height, offsetX, offsetY,
                decodePixels(bitDepth, width, height, pixels));
    }

    /** Finds the next occupied frame boundary in O(log n), independent of WZX table order. */
    private long nextFrameOffset(long currentOffset) {
        int low = 0;
        int high = occupiedFrameOffsets.length;
        // Upper bound: first offset strictly greater than currentOffset.
        while (low < high) {
            int middle = (low + high) >>> 1;
            if (occupiedFrameOffsets[middle] <= currentOffset) low = middle + 1;
            else high = middle;
        }
        return low == occupiedFrameOffsets.length ? imageLength : occupiedFrameOffsets[low];
    }

    private static int bytesPerPixel(int bitDepth) throws IOException {
        switch (bitDepth) {
            case 5: return 2;
            case 6: return 3;
            case 7: return 4;
            default: throw new IOException("Unsupported WZL pixel depth: " + bitDepth);
        }
    }

    /** WZL stores scanlines bottom-up; expose pixels in normal top-down row order. */
    private static int[] decodePixels(int bitDepth, int width, int height, byte[] source) {
        int bytesPerPixel = bitDepth == 5 ? 2 : bitDepth == 6 ? 3 : 4;
        int[] argb = new int[width * height];
        int cursor = 0;
        for (int sourceRow = 0; sourceRow < height; sourceRow++) {
            int targetRow = height - 1 - sourceRow;
            for (int x = 0; x < width; x++) {
                int b;
                int g;
                int r;
                int a = 255;
                if (bitDepth == 5) {
                    int value = (source[cursor++] & 0xff) | ((source[cursor++] & 0xff) << 8);
                    r = ((value >>> 11) & 0x1f) * 255 / 31;
                    g = ((value >>> 5) & 0x3f) * 255 / 63;
                    b = (value & 0x1f) * 255 / 31;
                } else {
                    b = source[cursor++] & 0xff;
                    g = source[cursor++] & 0xff;
                    r = source[cursor++] & 0xff;
                    if (bitDepth == 7) a = source[cursor++] & 0xff;
                }
                argb[targetRow * width + x] = (a << 24) | (r << 16) | (g << 8) | b;
            }
        }
        return argb;
    }

    private static byte[] inflateExact(byte[] packed, int expectedBytes) throws IOException {
        Inflater inflater = new Inflater();
        byte[] output = new byte[expectedBytes];
        byte[] overflowProbe = new byte[1];
        try {
            inflater.setInput(packed);
            int written = 0;
            while (!inflater.finished() && written < expectedBytes) {
                int count = inflater.inflate(output, written, expectedBytes - written);
                written += count;
                if (count == 0) {
                    if (inflater.needsDictionary()) throw new IOException("WZL zlib stream requires a dictionary");
                    if (inflater.needsInput()) break;
                    // A malformed stream must not spin forever when Inflater cannot make progress.
                    throw new IOException("WZL zlib stream made no decompression progress");
                }
            }
            if (!inflater.finished()) {
                int extra = inflater.inflate(overflowProbe);
                if (extra > 0) throw new IOException("WZL decompressed data exceeds declared dimensions");
            }
            if (!inflater.finished() || written != expectedBytes || inflater.getRemaining() != 0) {
                throw new IOException("WZL decompressed data length is invalid");
            }
            return output;
        } catch (DataFormatException e) {
            throw new IOException("Invalid WZL zlib payload", e);
        } finally {
            inflater.end();
        }
    }

    private void ensureOpen() throws IOException {
        if (closed) throw new IOException("WZL/WZX library is closed");
    }

    @Override public synchronized void close() throws IOException {
        if (!closed) {
            closed = true;
            if (legacyCompatibleLibrary != null) legacyCompatibleLibrary.close();
            else imageFile.close();
        }
    }

    public static final class Frame {
        public final int index;
        public final int width;
        public final int height;
        public final int offsetX;
        public final int offsetY;
        private final int[] argb;

        Frame(int index, int width, int height, int offsetX, int offsetY, int[] argb) {
            this.index = index;
            this.width = width;
            this.height = height;
            this.offsetX = offsetX;
            this.offsetY = offsetY;
            this.argb = argb;
        }

        public int pixel(int x, int y) {
            if (x < 0 || x >= width || y < 0 || y >= height) throw new IndexOutOfBoundsException();
            return argb[y * width + x];
        }

        public long pixelCount() { return (long) width * height; }

        public int[] pixels() { return argb.clone(); }
    }
}
