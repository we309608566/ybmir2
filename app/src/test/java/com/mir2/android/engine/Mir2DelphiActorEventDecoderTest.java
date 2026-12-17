package com.mir2.android.engine;

import org.junit.Test;
import static org.junit.Assert.*;

public class Mir2DelphiActorEventDecoderTest {
    @Test public void decodesPackedLittleEndianCharDescAndDirectionLightBytes() {
        byte[] body = new byte[] {
                18, 0, 27, 0, 9, 0, 0, 0
        };
        Mir2SessionResponse message = new Mir2SessionResponse(
                Mir2ProtocolMessageIds.SM_WALK, 9001, 12, 34, 0x0305,
                new String(body, java.nio.charset.StandardCharsets.ISO_8859_1));
        Mir2DelphiActorEventDecoder.ActorUpdate update =
                Mir2DelphiActorEventDecoder.decode(message);
        assertEquals(9001, update.id);
        assertEquals(12, update.tileX);
        assertEquals(34, update.tileY);
        assertEquals(5, update.direction);
        assertEquals(3, update.light);
        assertEquals(18, update.race);
        assertEquals(27, update.appearance);
        assertEquals(9, update.status);
        assertEquals(Mir2MonsterSpriteResolver.Action.WALK, update.action);
    }

    @Test public void recognizesDeathAndStandTransitionsButNotUnrelatedPackets() {
        byte[] body = new byte[8];
        String packed = new String(body, java.nio.charset.StandardCharsets.ISO_8859_1);
        Mir2SessionResponse death = new Mir2SessionResponse(
                Mir2ProtocolMessageIds.SM_DEATH, 1, 4, 5, 0, packed);
        assertEquals(Mir2MonsterSpriteResolver.Action.DIE,
                Mir2DelphiActorEventDecoder.decode(death).action);
        Mir2SessionResponse alive = new Mir2SessionResponse(
                Mir2ProtocolMessageIds.SM_ALIVE, 1, 4, 5, 0, packed);
        assertEquals(Mir2MonsterSpriteResolver.Action.STAND,
                Mir2DelphiActorEventDecoder.decode(alive).action);
        Mir2SessionResponse spaceMoveShow = new Mir2SessionResponse(
                Mir2ProtocolMessageIds.SM_SPACE_MOVE_SHOW, 2, 7, 8, 3, packed);
        assertEquals(Mir2MonsterSpriteResolver.Action.STAND,
                Mir2DelphiActorEventDecoder.decode(spaceMoveShow).action);
        Mir2SessionResponse item = new Mir2SessionResponse(
                Mir2ProtocolMessageIds.SM_ITEM_SHOW, 1, 4, 5, 0, "drop");
        assertNull(Mir2DelphiActorEventDecoder.decode(item));
    }

    @Test public void classifiesNpcAndHumanFeatureRaces() {
        byte[] npcBody = new byte[] { 10, 0, 23, 0, 0, 0, 0, 0 };
        Mir2DelphiActorEventDecoder.ActorUpdate npc = Mir2DelphiActorEventDecoder.decode(
                new Mir2SessionResponse(Mir2ProtocolMessageIds.SM_TURN, 8100, 2, 3, 4,
                        new String(npcBody, java.nio.charset.StandardCharsets.ISO_8859_1)));
        assertTrue(npc.isNpc());
        assertFalse(npc.isHuman());
        assertEquals(23, npc.appearance);

        byte[] humanBody = new byte[] { 0, 0, 0, 0, 0, 0, 0, 0 };
        Mir2DelphiActorEventDecoder.ActorUpdate human = Mir2DelphiActorEventDecoder.decode(
                new Mir2SessionResponse(Mir2ProtocolMessageIds.SM_TURN, 8101, 2, 3, 4,
                        new String(humanBody, java.nio.charset.StandardCharsets.ISO_8859_1)));
        assertTrue(human.isHuman());
        assertFalse(human.isNpc());
    }

    @Test public void rejectsTruncatedCharDesc() {
        Mir2SessionResponse message = new Mir2SessionResponse(
                Mir2ProtocolMessageIds.SM_RUN, 1, 4, 5, 0, "short");
        try {
            Mir2DelphiActorEventDecoder.decode(message);
            fail("truncated TCharDesc must be rejected");
        } catch (IllegalArgumentException expected) { }
    }
}
