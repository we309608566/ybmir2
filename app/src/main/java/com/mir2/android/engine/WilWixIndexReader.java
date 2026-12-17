package com.mir2.android.engine;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

/**
 * Strict reader for the 44-byte-title index layout used by legacy WIX and
 * the compatible WZX index layout: title[44], count[4], offsets[count].
 */
public final class WilWixIndexReader {
    public static final int TITLE_BYTES = 44;
    public static final int COUNT_OFFSET = 44;
    public static final int HEADER_BYTES = 48;
    /** Bounds index allocations on Android before expanding offsets into long arrays. */
    public static final int MAX_FRAME_COUNT = 1_000_000;
    private static final int POSITION_BYTES = 4;

    private WilWixIndexReader() { }

    public static Index parse(byte[] bytes, long imageFileLength) {
        if (bytes == null) throw new IllegalArgumentException("index bytes are required");
        if (imageFileLength < 0) throw new IllegalArgumentException("image file length cannot be negative");
        if (bytes.length < HEADER_BYTES) {
            throw new IllegalArgumentException("index header is truncated");
        }

        int titleLength = 0;
        while (titleLength < TITLE_BYTES && bytes[titleLength] != 0) titleLength++;
        String title = new String(bytes, 0, titleLength, StandardCharsets.ISO_8859_1);

        ByteBuffer input = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        int count = input.getInt(COUNT_OFFSET);
        if (count < 0) throw new IllegalArgumentException("index count is negative");
        if (count > MAX_FRAME_COUNT) {
            throw new IllegalArgumentException("index frame count exceeds supported limit");
        }
        long expectedLength = HEADER_BYTES + (long) count * POSITION_BYTES;
        if (expectedLength != bytes.length) {
            throw new IllegalArgumentException("index position table length does not match count");
        }

        long[] positions = new long[count];
        for (int i = 0; i < count; i++) {
            long position = input.getInt(HEADER_BYTES + i * POSITION_BYTES) & 0xffffffffL;
            if (position != 0 && position >= imageFileLength) {
                throw new IllegalArgumentException("index position is outside image file at index " + i);
            }
            positions[i] = position;
        }
        return new Index(title, positions);
    }

    public static final class Index {
        public final String title;
        private final long[] positions;

        private Index(String title, long[] positions) {
            this.title = title;
            this.positions = positions.clone();
        }

        public int size() { return positions.length; }
        public long position(int index) { return positions[index]; }
        public long[] positions() { return positions.clone(); }
    }
}
