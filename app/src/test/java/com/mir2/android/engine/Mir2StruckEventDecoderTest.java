package com.mir2.android.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import org.junit.Test;

public class Mir2StruckEventDecoderTest {
    @Test public void decodesVictimHpDamageAndAttackerMetadata() {
        byte[] body = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN)
                .putInt(0x01020304).putInt(0x05060708).putInt(0x11223344).putInt(1).array();
        Mir2SessionResponse event = new Mir2SessionResponse(
                Mir2ProtocolMessageIds.SM_STRUCK, 77, 42, 100, 13,
                new String(body, StandardCharsets.ISO_8859_1));

        Mir2StruckEventDecoder.Update update = Mir2StruckEventDecoder.decode(event);

        assertEquals(77, update.actorId);
        assertEquals(42, update.hp);
        assertEquals(100, update.maxHp);
        assertEquals(13, update.damage);
        assertEquals(0x01020304, update.feature);
        assertEquals(0x05060708, update.characterStatus);
        assertEquals(0x11223344, update.attackerId);
        assertEquals(1, update.magicFlag);
    }

    @Test public void rejectsWrongMessageAndTruncatedBody() {
        expectInvalid(new Mir2SessionResponse(14, 77, 42, 100, 13, ""));
        expectInvalid(new Mir2SessionResponse(
                Mir2ProtocolMessageIds.SM_STRUCK, 77, 42, 100, 13, "short"));
    }

    @Test public void rejectsImpossibleHpValues() {
        byte[] body = new byte[16];
        String encoded = new String(body, StandardCharsets.ISO_8859_1);
        expectInvalid(new Mir2SessionResponse(
                Mir2ProtocolMessageIds.SM_STRUCK, 77, 101, 100, 13, encoded));
    }

    private static void expectInvalid(Mir2SessionResponse event) {
        try {
            Mir2StruckEventDecoder.decode(event);
            fail("invalid SM_STRUCK event must be rejected");
        } catch (IllegalArgumentException expected) {
            // expected
        }
    }
}
