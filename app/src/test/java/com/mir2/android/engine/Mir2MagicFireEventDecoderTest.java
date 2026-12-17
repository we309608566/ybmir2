package com.mir2.android.engine;

import org.junit.Test;
import static org.junit.Assert.*;

public class Mir2MagicFireEventDecoderTest {
    @Test public void decodesBodylessRunGateLayout() {
        Mir2SessionResponse message = new Mir2SessionResponse(
                Mir2ProtocolMessageIds.SM_MAGIC_FIRE, 99, 12, 13, 0x0605, "");
        Mir2MagicFireEventDecoder.Event event = Mir2MagicFireEventDecoder.decode(message);
        assertEquals(99, event.casterId);
        assertEquals(5, event.effectType);
        assertEquals(6, event.effectNumber);
        assertEquals(12, event.targetX);
        assertEquals(13, event.targetY);
        assertEquals(0, event.targetId);
        assertFalse(event.delphiBodyLayout);
        assertEquals(5, event.renderEffectType());
    }

    @Test public void decodesDelphiBodyLayoutAndNormalizesEffectType() {
        byte[] targetX = new byte[] { 4, 3, 2, 1 };
        Mir2SessionResponse message = new Mir2SessionResponse(
                Mir2ProtocolMessageIds.SM_MAGIC_FIRE, 99, 0x11223344, 2, 6,
                new String(targetX, java.nio.charset.StandardCharsets.ISO_8859_1));
        Mir2MagicFireEventDecoder.Event event = Mir2MagicFireEventDecoder.decode(message);
        assertEquals(99, event.casterId);
        assertEquals(2, event.effectType);
        assertEquals(6, event.effectNumber);
        assertEquals(0x01020304, event.targetX);
        assertEquals(0, event.targetY);
        assertEquals(0x11223344, event.targetId);
        assertTrue(event.delphiBodyLayout);
        assertEquals(0, event.renderEffectType()); // Delphi mtExplosion
    }

    @Test public void mapsDelphiMagicTypesToRendererTypes() {
        int[] expected = {12, 1, 0, 3, 4, 5, 6, 7, 8, 9, 4, 11, 4, 15, 13, 14, 4};
        for (int type = 0; type < expected.length; type++) {
            byte[] targetId = new byte[] { 1, 0, 0, 0 };
            Mir2SessionResponse message = new Mir2SessionResponse(
                    Mir2ProtocolMessageIds.SM_MAGIC_FIRE, 7, 8, 13, (1 << 8) | type,
                    new String(targetId, java.nio.charset.StandardCharsets.ISO_8859_1));
            assertEquals("Delphi type " + type, expected[type],
                    Mir2MagicFireEventDecoder.decode(message).renderEffectType());
        }
    }

    @Test public void ignoresOtherMessagesAndRejectsMalformedMagicFireBodies() {
        Mir2SessionResponse item = new Mir2SessionResponse(
                Mir2ProtocolMessageIds.SM_ITEM_SHOW, 1, 2, 3, 4, "item");
        assertNull(Mir2MagicFireEventDecoder.decode(item));
        for (String body : new String[] {"x", "bad"}) {
            Mir2SessionResponse truncated = new Mir2SessionResponse(
                    Mir2ProtocolMessageIds.SM_MAGIC_FIRE, 1, 2, 3, 4, body);
            try {
                Mir2MagicFireEventDecoder.decode(truncated);
                fail("truncated MagicFire body must be rejected");
            } catch (IllegalArgumentException expected) { }
        }
    }
}
