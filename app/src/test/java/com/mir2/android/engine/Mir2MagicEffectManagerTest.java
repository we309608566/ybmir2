package com.mir2.android.engine;

import org.junit.Test;
import static org.junit.Assert.*;

public class Mir2MagicEffectManagerTest {
    private Mir2MagicFireEventDecoder.Event event(int caster, int type, int number) {
        return Mir2MagicFireEventDecoder.decode(new Mir2SessionResponse(
                Mir2ProtocolMessageIds.SM_MAGIC_FIRE, caster, 2, 3,
                (number << 8) | type, ""));
    }

    @Test public void resolvesUncommonDelphiEffectNumbersToTheirSourceLibraries() {
        assertEquals("Magic2.wzl", Mir2MagicEffectManager.effectLibraryForNumber(9));
        assertEquals("Magic2.wzl", Mir2MagicEffectManager.effectLibraryForNumber(28));
        assertEquals("Mon21.wzl", Mir2MagicEffectManager.effectLibraryForNumber(32));
        assertEquals("Mon22.wzl", Mir2MagicEffectManager.effectLibraryForNumber(37));
        assertEquals("Dragon.wzl", Mir2MagicEffectManager.effectLibraryForNumber(81));
        assertEquals("Dragon.wzl", Mir2MagicEffectManager.effectLibraryForNumber(82));
        assertEquals("Dragon.wzl", Mir2MagicEffectManager.effectLibraryForNumber(83));
        assertEquals("Dragon.wzl", Mir2MagicEffectManager.effectLibraryForNumber(90));
        assertEquals(140, Mir2MagicEffectManager.effectBaseForNumber(81));
        assertEquals(160, Mir2MagicEffectManager.effectBaseForNumber(82));
        assertEquals(180, Mir2MagicEffectManager.effectBaseForNumber(83));
        assertEquals(350, Mir2MagicEffectManager.effectBaseForNumber(90));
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

    @Test public void rendersDelphiExplosionAndSpecialMonsterMagicTypes() {
        Mir2MagicEffectManager manager = new Mir2MagicEffectManager();
        byte[] target = new byte[] { 8, 0, 0, 0 };
        Mir2MagicFireEventDecoder.Event explosion = Mir2MagicFireEventDecoder.decode(
                new Mir2SessionResponse(Mir2ProtocolMessageIds.SM_MAGIC_FIRE,
                        10, 77, 2, 0x0102,
                        new String(target, java.nio.charset.StandardCharsets.ISO_8859_1)));
        assertTrue(explosion.delphiBodyLayout);
        assertEquals(0, explosion.renderEffectType());
        assertTrue(manager.add(explosion, 24, 16, 40, 32));

        Mir2MagicFireEventDecoder.Event monsterMagic = Mir2MagicFireEventDecoder.decode(
                new Mir2SessionResponse(Mir2ProtocolMessageIds.SM_MAGIC_FIRE,
                        10, 77, 2, 0x1f0d,
                        new String(target, java.nio.charset.StandardCharsets.ISO_8859_1)));
        assertEquals(15, monsterMagic.renderEffectType());
        assertTrue(manager.add(monsterMagic, 24, 16, 40, 32));
        Mir2MagicFireEventDecoder.Event monsterMagic22 = Mir2MagicFireEventDecoder.decode(
                new Mir2SessionResponse(Mir2ProtocolMessageIds.SM_MAGIC_FIRE,
                        11, 77, 2, 0x240d,
                        new String(target, java.nio.charset.StandardCharsets.ISO_8859_1)));
        assertTrue(manager.add(monsterMagic22, 24, 16, 40, 32));
        assertEquals(3, manager.activeCount());
    }

    @Test public void rendersSourceMappedDelphiExplosionAndSkipsUnknownWMon21Number() {
        Mir2MagicEffectManager manager = new Mir2MagicEffectManager();
        byte[] targetX = new byte[] { 5, 0, 0, 0 };
        Mir2MagicFireEventDecoder.Event explosion = Mir2MagicFireEventDecoder.decode(
                new Mir2SessionResponse(Mir2ProtocolMessageIds.SM_MAGIC_FIRE,
                        20, 2, 1, 0x0102,
                        new String(targetX, java.nio.charset.StandardCharsets.ISO_8859_1)));
        assertTrue(manager.add(explosion, 24, 16));
        assertEquals(1, manager.activeCount());

        Mir2MagicFireEventDecoder.Event dedicatedWMon21 = Mir2MagicFireEventDecoder.decode(
                new Mir2SessionResponse(Mir2ProtocolMessageIds.SM_MAGIC_FIRE,
                        21, 2, 1, 0x200d,
                        new String(targetX, java.nio.charset.StandardCharsets.ISO_8859_1)));
        assertFalse("WMon21 effect must not be substituted with a generic Magic.wzl explosion",
                manager.add(dedicatedWMon21, 24, 16));
        assertEquals(1, manager.activeCount());
    }

    @Test public void hugeFrameDeltaAfterPriorProgressCannotOverflowEffectLifetime() {
        Mir2MagicEffectManager manager = new Mir2MagicEffectManager();
        assertTrue(manager.add(event(10, 0, 1), 24, 16));
        manager.advance(100);
        manager.advance(Long.MAX_VALUE);
        assertEquals("effect must expire after a saturated frame delta", 0, manager.activeCount());
    }

    @Test public void boundsActiveEffectListAndKeepsNewestServerEvents() {
        Mir2MagicEffectManager manager = new Mir2MagicEffectManager();
        for (int caster = 1; caster <= 129; caster++) {
            assertTrue(manager.add(event(caster, 0, 1), 24, 16));
        }
        assertEquals(128, manager.activeCount());
        manager.clearForCaster(1);
        assertEquals("oldest overflow effect is discarded first", 128, manager.activeCount());
        manager.clearForCaster(2);
        assertEquals(127, manager.activeCount());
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
