package com.mir2.android.engine;

import org.junit.Test;
import static org.junit.Assert.*;

public class Mir2MagicFireEventDecoderTest {
    @Test public void decodesDelphiMagicFireFields() {
        byte[] targetX = new byte[] { 4, 3, 2, 1 };
        Mir2SessionResponse message = new Mir2SessionResponse(
                Mir2ProtocolMessageIds.SM_MAGIC_FIRE, 99, 0x11223344, 2, 6,
                new String(targetX, java.nio.charset.StandardCharsets.ISO_8859_1));
        Mir2MagicFireEventDecoder.Event event = Mir2MagicFireEventDecoder.decode(message);
        assertTrue(event.delphiBodyLayout);
        assertEquals(99, event.casterId);
        assertEquals(2, event.effectType);
        assertEquals(6, event.effectNumber);
        assertEquals(0x01020304, event.targetX);
        assertEquals(0, event.targetY);
        assertEquals(0x11223344, event.targetId);
        assertEquals(0, event.renderEffectType());
    }

    @Test public void decodesPackedRunGateMagicFireFields() {
        byte[] targetId = new byte[] { 4, 3, 2, 1 };
        Mir2SessionResponse message = new Mir2SessionResponse(
                Mir2ProtocolMessageIds.SM_MAGIC_FIRE, 99, 12, 13, 0x0602,
                new String(targetId, java.nio.charset.StandardCharsets.ISO_8859_1));
        Mir2MagicFireEventDecoder.Event event = Mir2MagicFireEventDecoder.decode(message);
        assertFalse(event.delphiBodyLayout);
        assertEquals(99, event.casterId);
        assertEquals(2, event.effectType);
        assertEquals(6, event.effectNumber);
        assertEquals(12, event.targetX);
        assertEquals(13, event.targetY);
        assertEquals(0x01020304, event.targetId);
        assertEquals(2, event.renderEffectType());
    }

    @Test public void decodesBodylessPackedRunGateMagicFireFields() {
        Mir2SessionResponse message = new Mir2SessionResponse(
                Mir2ProtocolMessageIds.SM_MAGIC_FIRE, 7, 8, 9, 0x0403, "");
        Mir2MagicFireEventDecoder.Event event = Mir2MagicFireEventDecoder.decode(message);
        assertFalse(event.delphiBodyLayout);
        assertEquals(3, event.effectType);
        assertEquals(4, event.effectNumber);
        assertEquals(8, event.targetX);
        assertEquals(9, event.targetY);
        assertEquals(0, event.targetId);
    }

    @Test public void mapsAllDelphiMagicTypesToSceneEffectTypes() {
        int[] expected = {12, 1, 0, 3, 4, 5, 6, 7, 8, 9, 4, 11, 4, 15, 13, 14, 4};
        byte[] targetX = new byte[] { 1, 0, 0, 0 };
        for (int type = 0; type < expected.length; type++) {
            Mir2SessionResponse message = new Mir2SessionResponse(
                    Mir2ProtocolMessageIds.SM_MAGIC_FIRE, 7, 8, type, 1,
                    new String(targetX, java.nio.charset.StandardCharsets.ISO_8859_1));
            Mir2MagicFireEventDecoder.Event event = Mir2MagicFireEventDecoder.decode(message);
            assertEquals("type " + type, expected[type], event.renderEffectType());
        }
    }

    @Test public void ignoresOtherMessagesAndRejectsTruncatedMagicFireBody() {
        Mir2SessionResponse item = new Mir2SessionResponse(
                Mir2ProtocolMessageIds.SM_ITEM_SHOW, 1, 2, 3, 4, "item");
        assertNull(Mir2MagicFireEventDecoder.decode(item));
        Mir2SessionResponse truncated = new Mir2SessionResponse(
                Mir2ProtocolMessageIds.SM_MAGIC_FIRE, 1, 2, 3, 4, "bad");
        try {
            Mir2MagicFireEventDecoder.decode(truncated);
            fail("truncated magic-fire target ID must be rejected");
        } catch (IllegalArgumentException expected) { }
    }
}
