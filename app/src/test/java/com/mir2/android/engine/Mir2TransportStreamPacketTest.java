package com.mir2.android.engine;

import org.junit.Test;
import java.nio.charset.StandardCharsets;
import java.util.List;
import static org.junit.Assert.*;

public class Mir2TransportStreamPacketTest {
    @Test public void decodesMultipleServerPacketsFromFragmentedReads() {
        Mir2TransportStream stream = new Mir2TransportStream();
        byte[] h1 = Mir2ProtocolCodec.encodeMessage(520, 0, 0, 0, 0);
        byte[] b1 = Mir2ProtocolCodec.encodeString("*Hero/0/0/1/0");
        byte[] p1 = join(h1, b1);
        byte[] p2 = Mir2ProtocolCodec.encodeMessage(525, 1, 0, 0, 0);
        byte[] f1 = Mir2ProtocolCodec.serverFrame(p1);
        byte[] f2 = Mir2ProtocolCodec.serverFrame(p2);
        byte[] all = join(f1, f2);

        assertTrue(stream.feedPackets(slice(all, 0, 7)).isEmpty());
        List<Mir2ProtocolPacket> packets = stream.feedPackets(slice(all, 7, all.length));
        assertEquals(2, packets.size());
        assertEquals(520, packets.get(0).ident);
        assertEquals("*Hero/0/0/1/0", packets.get(0).bodyUtf8());
        assertEquals(525, packets.get(1).ident);
    }

    @Test public void decodesBinaryServerPacketWithoutUtf8Conversion() {
        byte[] raw = new byte[]{0, 1, 2, 3, (byte) 0xfe};
        byte[] header = Mir2ProtocolCodec.encodeMessage(50, 1, 8, 9, 4);
        byte[] body = Mir2ProtocolCodec.encode6Bit(raw);
        byte[] frame = Mir2ProtocolCodec.serverFrame(join(header, body));
        Mir2ProtocolPacket packet = new Mir2TransportStream().feedPackets(frame).get(0);
        assertArrayEquals(raw, packet.bodyBytes());
        assertEquals(50, packet.ident);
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
