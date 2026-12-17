package com.mir2.android.engine;

import org.junit.Test;
import static org.junit.Assert.*;

public class Mir2MagicEffectManagerTest {
    private Mir2MagicFireEventDecoder.Event event(int caster, int type, int number) {
        byte[] targetId = new byte[] { 1, 0, 0, 0 };
        return Mir2MagicFireEventDecoder.decode(new Mir2SessionResponse(
                Mir2ProtocolMessageIds.SM_MAGIC_FIRE, caster, 2, 3,
                (number << 8) | type,
                new String(targetId, java.nio.charset.StandardCharsets.ISO_8859_1)));
    }

    @Test public void fliesToTargetThenPlaysExplosionAndExpires() {
        Mir2MagicEffectManager manager = new Mir2MagicEffectManager();
        assertTrue(manager.add(event(10, 1, 1), 24, 16));
        assertEquals(1, manager.activeCount());

        // Six 50 ms fly frames transition into the ten-frame impact animation.
        manager.advance(300);
        assertEquals(1, manager.activeCount());
        manager.advance(500);
        assertEquals(0, manager.activeCount());
    }

    @Test public void noEffectTypeIsIgnoredAndCasterFailureCancelsOnlyItsEffects() {
        Mir2MagicEffectManager manager = new Mir2MagicEffectManager();
        assertFalse(manager.add(event(10, 4, 1), 24, 16));
        assertTrue(manager.add(event(10, 0, 1), 24, 16));
        assertTrue(manager.add(event(11, 0, 1), 24, 16));
        assertEquals(2, manager.activeCount());
        manager.clearForCaster(10);
        assertEquals(1, manager.activeCount());
        manager.clear();
        assertEquals(0, manager.activeCount());
    }
}
