package com.mir2.android.engine;

import org.junit.Test;
import java.nio.charset.StandardCharsets;
import java.util.List;
import static org.junit.Assert.*;

public class Mir2FrameDecoderTest {
    private static byte[] bytes(String value) {
        return value.getBytes(StandardCharsets.US_ASCII);
    }

    @Test public void assemblesAFrameSplitAcrossSocketReads() {
        Mir2FrameDecoder decoder = new Mir2FrameDecoder();
        assertTrue(decoder.feed(bytes("#0ABC")).isEmpty());
        assertEquals(4, decoder.bufferedByteCount());
        List<byte[]> frames = decoder.feed(bytes("!"));
        assertEquals(1, frames.size());
        assertEquals("#0ABC!", new String(frames.get(0), StandardCharsets.US_ASCII));
        assertEquals(0, decoder.bufferedByteCount());
    }

    @Test public void emitsSeveralFramesFromOneSocketReadInOrder() {
        Mir2FrameDecoder decoder = new Mir2FrameDecoder();
        List<byte[]> frames = decoder.feed(bytes("noise#0A!#B!tail"));
        assertEquals(2, frames.size());
        assertEquals("#0A!", new String(frames.get(0), StandardCharsets.US_ASCII));
        assertEquals("#B!", new String(frames.get(1), StandardCharsets.US_ASCII));
        assertEquals(0, decoder.bufferedByteCount());
    }

    @Test public void resynchronizesAtNextStartMarkerAfterTruncatedFrame() {
        Mir2FrameDecoder decoder = new Mir2FrameDecoder();
        decoder.feed(bytes("#unfinished"));
        List<byte[]> frames = decoder.feed(bytes("#1OK!"));
        assertEquals(1, frames.size());
        assertEquals("#1OK!", new String(frames.get(0), StandardCharsets.US_ASCII));
    }

    @Test public void dropsOversizedFrameAndAcceptsFollowingValidFrame() {
        Mir2FrameDecoder decoder = new Mir2FrameDecoder(5);
        List<byte[]> frames = decoder.feed(bytes("#123456789!#OK!"));
        assertEquals(1, frames.size());
        assertEquals("#OK!", new String(frames.get(0), StandardCharsets.US_ASCII));
        assertEquals(0, decoder.bufferedByteCount());
    }

    @Test public void resetDiscardsAnIncompleteFrame() {
        Mir2FrameDecoder decoder = new Mir2FrameDecoder();
        decoder.feed(bytes("#partial"));
        decoder.reset();
        assertEquals(0, decoder.bufferedByteCount());
        assertTrue(decoder.feed(bytes("ignored")).isEmpty());
        assertEquals(1, decoder.feed(bytes("#new!")).size());
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsFrameLimitsTooSmallToContainAFrame() {
        new Mir2FrameDecoder(2);
    }
}
