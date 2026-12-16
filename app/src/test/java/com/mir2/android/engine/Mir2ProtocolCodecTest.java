package com.mir2.android.engine;

import org.junit.Test;
import java.nio.charset.StandardCharsets;
import static org.junit.Assert.*;

public class Mir2ProtocolCodecTest {
    @Test public void encodesAndDecodesDefaultMessageInLittleEndian6BitFormat() {
        byte[] encoded = Mir2ProtocolCodec.encodeMessage(2001, 0, 0, 0, 0);
        assertEquals(16, encoded.length);
        int[] decoded = Mir2ProtocolCodec.decodeMessage(encoded);
        assertArrayEquals(new int[]{0, 2001, 0, 0, 0}, decoded);
    }

    @Test public void roundTripsCredentialAndChineseServerNameBodies() {
        for (String value : new String[]{"111111/111111", "本地模拟区/1", "111111/Hero/1357911/120040918/9"}) {
            assertEquals(value, Mir2ProtocolCodec.decodeString(Mir2ProtocolCodec.encodeString(value)));
        }
    }

    @Test public void preservesPasswordPunctuationWithoutLossySubstitution() {
        String password = "a~b'c_9";
        assertEquals(password,
                Mir2ProtocolCodec.decodeString(Mir2ProtocolCodec.encodeString(password)));
    }

    @Test public void formatsSequencedClientAndUnsequencedServerFrames() {
        byte[] payload = Mir2ProtocolCodec.encodeMessage(2001, 0, 0, 0, 0);
        byte[] client = Mir2ProtocolCodec.clientFrame(payload, 3);
        assertEquals("#3", new String(client, 0, 2, StandardCharsets.US_ASCII));
        assertEquals(16, Mir2ProtocolCodec.framePayload(client, true).length);
        byte[] server = Mir2ProtocolCodec.serverFrame(payload);
        assertEquals('#', server[0]);
        assertEquals(16, Mir2ProtocolCodec.framePayload(server, false).length);
    }
}
