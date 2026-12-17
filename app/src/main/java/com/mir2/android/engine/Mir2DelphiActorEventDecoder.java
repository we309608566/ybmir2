package com.mir2.android.engine;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

/** Decodes the packed TCharDesc payload used by the original Delphi world actor messages. */
public final class Mir2DelphiActorEventDecoder {
    public static final class ActorUpdate {
        public final int id;
        public final int tileX;
        public final int tileY;
        public final int direction;
        public final int light;
        public final int feature;
        public final int status;
        public final int race;
        public final int appearance;
        public final Mir2MonsterSpriteResolver.Action action;

        private ActorUpdate(Mir2SessionResponse message, int feature, int status,
                            Mir2MonsterSpriteResolver.Action action) {
            id = message.recog;
            tileX = message.param;
            tileY = message.tag;
            direction = message.series & 0xff;
            light = (message.series >>> 8) & 0xff;
            this.feature = feature;
            this.status = status;
            race = feature & 0xff;
            appearance = (feature >>> 16) & 0xffff;
            this.action = action;
        }
    }

    private Mir2DelphiActorEventDecoder() { }

    /** Returns null for messages that are not TCharDesc actor updates. */
    public static ActorUpdate decode(Mir2SessionResponse message) {
        if (message == null) throw new IllegalArgumentException("message is required");
        Mir2MonsterSpriteResolver.Action action = actionFor(message.ident);
        if (action == null) return null;
        byte[] bytes = message.body.getBytes(StandardCharsets.ISO_8859_1);
        if (bytes.length < 8) {
            throw new IllegalArgumentException("SM_" + message.ident + " requires an 8-byte TCharDesc");
        }
        ByteBuffer body = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        return new ActorUpdate(message, body.getInt(), body.getInt(), action);
    }

    private static Mir2MonsterSpriteResolver.Action actionFor(int ident) {
        switch (ident) {
            case Mir2ProtocolMessageIds.SM_TURN:
            case Mir2ProtocolMessageIds.SM_MOVE_FAIL:
            case Mir2ProtocolMessageIds.SM_ALIVE:
            case Mir2ProtocolMessageIds.SM_SIT_DOWN:
                return Mir2MonsterSpriteResolver.Action.STAND;
            case Mir2ProtocolMessageIds.SM_WALK:
            case Mir2ProtocolMessageIds.SM_RUN:
            case Mir2ProtocolMessageIds.SM_RUSH:
            case Mir2ProtocolMessageIds.SM_RUSH_KUNG:
            case Mir2ProtocolMessageIds.SM_BACKSTEP:
            case Mir2ProtocolMessageIds.SM_HORSE_RUN:
                return Mir2MonsterSpriteResolver.Action.WALK;
            case Mir2ProtocolMessageIds.SM_HIT:
            case Mir2ProtocolMessageIds.SM_HEAVY_HIT:
            case Mir2ProtocolMessageIds.SM_BIG_HIT:
            case Mir2ProtocolMessageIds.SM_POWER_HIT:
            case Mir2ProtocolMessageIds.SM_LONG_HIT:
            case Mir2ProtocolMessageIds.SM_WIDE_HIT:
            case Mir2ProtocolMessageIds.SM_CRUSH_HIT:
            case Mir2ProtocolMessageIds.SM_TWIN_HIT:
                return Mir2MonsterSpriteResolver.Action.ATTACK;
            case Mir2ProtocolMessageIds.SM_DEATH:
                return Mir2MonsterSpriteResolver.Action.DIE;
            case Mir2ProtocolMessageIds.SM_NOW_DEATH:
            case Mir2ProtocolMessageIds.SM_SKELETON:
                return Mir2MonsterSpriteResolver.Action.DEATH;
            default:
                return null;
        }
    }
}
