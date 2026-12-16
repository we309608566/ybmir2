package com.mir2.android.engine;

import org.junit.Test;
import java.nio.charset.StandardCharsets;
import java.util.List;
import static org.junit.Assert.*;

public class Mir2TransportStreamTest {
    private static byte[] bytes(String value) {
        return value.getBytes(StandardCharsets.US_ASCII);
    }

    @Test public void extractsServerPayloadAfterFragmentedAndCoalescedReads() {
        Mir2TransportStream stream = new Mir2TransportStream();
        assertTrue(stream.feed(bytes("noise#ABC")).isEmpty());
        assertEquals(4, stream.bufferedByteCount());
        List<byte[]> payloads = stream.feed(bytes("!#DEF!tail"));
        assertEquals(2, payloads.size());
        assertEquals("ABC", new String(payloads.get(0), StandardCharsets.US_ASCII));
        assertEquals("DEF", new String(payloads.get(1), StandardCharsets.US_ASCII));
        assertEquals(0, stream.bufferedByteCount());
    }

    @Test public void extractsClientPayloadOnlyAfterValidSequencePrefix() {
        Mir2TransportStream stream = new Mir2TransportStream(true, 128);
        List<byte[]> payloads = stream.feed(bytes("#7PAYLOAD!"));
        assertEquals(1, payloads.size());
        assertEquals("PAYLOAD", new String(payloads.get(0), StandardCharsets.US_ASCII));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsClientFrameWithoutSequenceDigit() {
        new Mir2TransportStream(true, 128).feed(bytes("#XPAYLOAD!"));
    }

    @Test public void resetClearsPartialSocketFrame() {
        Mir2TransportStream stream = new Mir2TransportStream();
        stream.feed(bytes("#unfinished"));
        stream.reset();
        assertEquals(0, stream.bufferedByteCount());
        assertTrue(stream.feed(bytes("ignored")).isEmpty());
    }
}
