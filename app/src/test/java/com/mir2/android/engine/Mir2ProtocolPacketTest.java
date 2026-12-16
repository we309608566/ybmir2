package com.mir2.android.engine;

import org.junit.Test;
import java.nio.charset.StandardCharsets;
import static org.junit.Assert.*;

public class Mir2ProtocolPacketTest {
    @Test public void decodesHeaderAndUtf8BodySeparately() {
        byte[] header = Mir2ProtocolCodec.encodeMessage(520, 7, 2, 3, 4);
        byte[] body = Mir2ProtocolCodec.encodeString("*Hero/0/0/1/0");
        byte[] payload = new byte[header.length + body.length];
        System.arraycopy(header, 0, payload, 0, header.length);
        System.arraycopy(body, 0, payload, header.length, body.length);

        Mir2ProtocolPacket packet = Mir2ProtocolPacket.decode(payload);
        assertEquals(7, packet.recog);
        assertEquals(520, packet.ident);
        assertEquals(2, packet.param);
        assertEquals(3, packet.tag);
        assertEquals(4, packet.series);
        assertEquals("*Hero/0/0/1/0", packet.bodyUtf8());
    }

    @Test public void preservesBinaryAppearanceBodyBytes() {
        byte[] raw = new byte[]{0, 1, 2, 3, (byte) 0x80, (byte) 0xff};
        byte[] header = Mir2ProtocolCodec.encodeMessage(50, 1, 10, 11, 4);
        byte[] body = Mir2ProtocolCodec.encode6Bit(raw);
        byte[] payload = new byte[header.length + body.length];
        System.arraycopy(header, 0, payload, 0, header.length);
        System.arraycopy(body, 0, payload, header.length, body.length);
        assertArrayEquals(raw, Mir2ProtocolPacket.decode(payload).bodyBytes());
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsTruncatedMessageHeader() {
        Mir2ProtocolPacket.decode("short".getBytes(StandardCharsets.US_ASCII));
    }

    @Test public void bodyIsReturnedAsIndependentDecodedCopy() {
        byte[] header = Mir2ProtocolCodec.encodeMessage(505, 0, 0, 0, 0);
        byte[] encodedBody = Mir2ProtocolCodec.encodeString("x");
        byte[] payload = new byte[header.length + encodedBody.length];
        System.arraycopy(header, 0, payload, 0, header.length);
        System.arraycopy(encodedBody, 0, payload, header.length, encodedBody.length);
        Mir2ProtocolPacket packet = Mir2ProtocolPacket.decode(payload);
        byte[] body = packet.bodyBytes();
        body[0] = 42;
        assertEquals("x", packet.bodyUtf8());
    }
}
