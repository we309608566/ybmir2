package com.mir2.android.engine;

import org.junit.Test;
import java.nio.charset.StandardCharsets;
import java.util.List;
import static org.junit.Assert.*;

public class Mir2ProtocolConnectionTest {
    @Test public void encodesClientRequestsWithSequenceDigitsOneThroughNineThenWraps() {
        Mir2ProtocolConnection connection = new Mir2ProtocolConnection();
        for (int i = 1; i <= 10; i++) {
            byte[] frame = connection.encodeRequest(2001, 0, 0, 0, 0,
                    Mir2ProtocolCodec.encodeString("111111/111111"));
            assertEquals('#', frame[0]);
            assertEquals((byte) ('0' + (i == 10 ? 1 : i)), frame[1]);
            assertEquals('!', frame[frame.length - 1]);
            int[] header = Mir2ProtocolCodec.decodeMessage(
                    Mir2ProtocolCodec.framePayload(frame, true));
            assertEquals(2001, header[1]);
        }
    }

    @Test public void framesHeaderlessRunLoginAndSharesTheConnectionSequence() {
        Mir2ProtocolConnection connection = new Mir2ProtocolConnection();
        byte[] raw = connection.encodeRawRequest(
                Mir2ProtocolCodec.encodeString("**111111/Hero/1357911/120040918/9"));
        assertEquals('#', raw[0]);
        assertEquals('1', raw[1]);
        assertEquals("**111111/Hero/1357911/120040918/9",
                Mir2ProtocolCodec.decodeString(Mir2ProtocolCodec.framePayload(raw, true)));
        byte[] next = connection.encodeRequest(1018, 0, 0, 0, 0, null);
        assertEquals('2', next[1]);
    }

    @Test public void receivesFragmentedAndCoalescedServerPackets() {
        Mir2ProtocolConnection connection = new Mir2ProtocolConnection();
        byte[] a = Mir2ProtocolCodec.serverFrame(
                Mir2ProtocolCodec.encodeMessage(529, 0, 0, 0, 0));
        byte[] b = Mir2ProtocolCodec.serverFrame(
                Mir2ProtocolCodec.encodeMessage(530, 0, 0, 0, 0));
        byte[] all = join(a, b);
        assertTrue(connection.receive(slice(all, 0, 5)).isEmpty());
        List<Mir2ProtocolPacket> packets = connection.receive(slice(all, 5, all.length));
        assertEquals(2, packets.size());
        assertEquals(529, packets.get(0).ident);
        assertEquals(530, packets.get(1).ident);
    }

    @Test public void resetStartsNewSequenceAndDropsPartialResponse() {
        Mir2ProtocolConnection connection = new Mir2ProtocolConnection();
        connection.encodeRequest(2000, 120040918, 0, 0, 0, null);
        connection.receive(new byte[]{'#', 'x', 'y'});
        connection.reset();
        byte[] next = connection.encodeRequest(2000, 120040918, 0, 0, 0, null);
        assertEquals('1', next[1]);
        assertEquals(0, connection.receive("discarded".getBytes(StandardCharsets.US_ASCII)).size());
    }

    private static byte[] join(byte[] a, byte[] b) {
        byte[] out = new byte[a.length + b.length];
        System.arraycopy(a, 0, out, 0, a.length);
        System.arraycopy(b, 0, out, a.length, b.length);
        return out;
    }

    private static byte[] slice(byte[] source, int start, int end) {
        return java.util.Arrays.copyOfRange(source, start, end);
    }
}
