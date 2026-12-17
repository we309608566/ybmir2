package com.mir2.android.engine;

import org.junit.Test;
import static org.junit.Assert.*;

public class Mir2ProtocolMessageIdsTest {
    @Test public void recognizesAllDelphiActorAttackAndProjectileActionMessages() {
        int[] attackMessages = {
                Mir2ProtocolMessageIds.SM_HIT,
                Mir2ProtocolMessageIds.SM_HEAVY_HIT,
                Mir2ProtocolMessageIds.SM_BIG_HIT,
                Mir2ProtocolMessageIds.SM_POWER_HIT,
                Mir2ProtocolMessageIds.SM_LONG_HIT,
                Mir2ProtocolMessageIds.SM_WIDE_HIT,
                Mir2ProtocolMessageIds.SM_CRUSH_HIT,
                Mir2ProtocolMessageIds.SM_TWIN_HIT,
                Mir2ProtocolMessageIds.SM_FLY_AXE,
                Mir2ProtocolMessageIds.SM_LIGHTING
        };
        for (int ident : attackMessages) {
            assertTrue("message " + ident + " must trigger an actor attack action",
                    Mir2ProtocolMessageIds.isActorAttackAction(ident));
        }
    }

    @Test public void doesNotClassifyMovementOrVisibilityAsAttackActions() {
        assertFalse(Mir2ProtocolMessageIds.isActorAttackAction(
                Mir2ProtocolMessageIds.SM_WALK));
        assertFalse(Mir2ProtocolMessageIds.isActorAttackAction(
                Mir2ProtocolMessageIds.SM_HIDE));
        assertFalse(Mir2ProtocolMessageIds.isActorAttackAction(
                Mir2ProtocolMessageIds.SM_MAGIC_FIRE));
    }
}
