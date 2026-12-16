package com.mir2.android.engine;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

/**
 * Strict reader for the legacy 44-byte-title WIX index layout.
 * This is deliberately separate from the primary WZL/WZX decoder.
 */
public final class WilWixIndexReader {
    public static final int TITLE_BYTES = 44;
    public static final int COUNT_OFFSET = 44;
    public static final int HEADER_BYTES = 48;
    private static final int POSITION_BYTES = 4;

    private WilWixIndexReader() { }

    public static Index parse(byte[] bytes, long wilFileLength) {
        if (bytes == null) throw new IllegalArgumentException("WIX bytes are required");
        if (wilFileLength < 0) throw new IllegalArgumentException("WIL file length cannot be negative");
        if (bytes.length < HEADER_BYTES) {
            throw new IllegalArgumentException("WIX header is truncated");
        }

        int titleLength = 0;
        while (titleLength < TITLE_BYTES && bytes[titleLength] != 0) titleLength++;
        String title = new String(bytes, 0, titleLength, StandardCharsets.ISO_8859_1);

        ByteBuffer input = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        int count = input.getInt(COUNT_OFFSET);
        if (count < 0) throw new IllegalArgumentException("WIX index count is negative");
        long expectedLength = HEADER_BYTES + (long) count * POSITION_BYTES;
        if (expectedLength != bytes.length) {
            throw new IllegalArgumentException("WIX position table length does not match index count");
        }

        long[] positions = new long[count];
        for (int i = 0; i < count; i++) {
            long position = Integer.toUnsignedLong(input.getInt(HEADER_BYTES + i * POSITION_BYTES));
            if (position != 0 && position >= wilFileLength) {
                throw new IllegalArgumentException("WIX position is outside the WIL file at index " + i);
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
