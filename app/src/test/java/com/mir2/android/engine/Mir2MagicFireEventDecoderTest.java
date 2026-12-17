package com.mir2.android.engine;

import org.junit.Test;
import static org.junit.Assert.*;

public class Mir2MagicFireEventDecoderTest {
    @Test public void decodesMagicTypeNumberTargetCoordinatesAndTargetId() {
        byte[] target = new byte[] { 4, 3, 2, 1 };
        Mir2SessionResponse message = new Mir2SessionResponse(
                Mir2ProtocolMessageIds.SM_MAGIC_FIRE, 99, 12, 13, 0x0605,
                new String(target, java.nio.charset.StandardCharsets.ISO_8859_1));
        Mir2MagicFireEventDecoder.Event event = Mir2MagicFireEventDecoder.decode(message);
        assertEquals(99, event.casterId);
        assertEquals(5, event.effectType);
        assertEquals(6, event.effectNumber);
        assertEquals(12, event.targetX);
        assertEquals(13, event.targetY);
        assertEquals(0x01020304, event.targetId);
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
