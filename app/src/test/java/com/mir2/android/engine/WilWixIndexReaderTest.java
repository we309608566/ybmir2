package com.mir2.android.engine;

import org.junit.Test;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import static org.junit.Assert.*;

public class WilWixIndexReaderTest {
    private static byte[] fixture(int... positions) {
        ByteBuffer data = ByteBuffer.allocate(48 + positions.length * 4).order(ByteOrder.LITTLE_ENDIAN);
        data.put("WEMADE Entertainment inc.".getBytes(StandardCharsets.US_ASCII));
        data.position(44);
        data.putInt(positions.length);
        for (int position : positions) data.putInt(position);
        return data.array();
    }

    @Test public void reads44ByteTitleCountAndLittleEndianOffsets() {
        WilWixIndexReader.Index index = WilWixIndexReader.parse(fixture(1080, 1089, 1098), 4096);
        assertTrue(index.title.startsWith("WEMADE Entertainment inc."));
        assertEquals(3, index.size());
        assertEquals(1080, index.position(0));
        assertEquals(1089, index.position(1));
        assertEquals(1098, index.position(2));
    }

    @Test public void permitsZeroOffsetsForEmptyFrames() {
        WilWixIndexReader.Index index = WilWixIndexReader.parse(fixture(0, 100), 200);
        assertEquals(0, index.position(0));
        assertEquals(100, index.position(1));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsTruncatedHeader() {
        WilWixIndexReader.parse(new byte[47], 100);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsMismatchedIndexCount() {
        WilWixIndexReader.parse(fixture(1, 2), 100);
        byte[] malformed = fixture(1, 2);
        ByteBuffer.wrap(malformed).order(ByteOrder.LITTLE_ENDIAN).putInt(44, 3);
        WilWixIndexReader.parse(malformed, 100);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsFrameCountThatWouldExhaustAndroidMemory() {
        byte[] oversized = new byte[48 + (WilWixIndexReader.MAX_FRAME_COUNT + 1) * 4];
        ByteBuffer.wrap(oversized).order(ByteOrder.LITTLE_ENDIAN)
                .putInt(44, WilWixIndexReader.MAX_FRAME_COUNT + 1);
        WilWixIndexReader.parse(oversized, Long.MAX_VALUE);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsOffsetsOutsideImageFile() {
        WilWixIndexReader.parse(fixture(99), 99);
    }
}
