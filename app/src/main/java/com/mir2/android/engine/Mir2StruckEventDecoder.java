package com.mir2.android.engine;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

/** Decodes the Delphi TMessageBodyWL carried by SM_STRUCK. */
public final class Mir2StruckEventDecoder {
    public static final class Update {
        public final int actorId;
        public final int hp;
        public final int maxHp;
        public final int damage;
        public final int feature;
        public final int characterStatus;
        public final int attackerId;
        public final int magicFlag;

        private Update(Mir2SessionResponse event, int feature, int characterStatus,
                       int attackerId, int magicFlag) {
            actorId = event.recog;
            hp = event.param;
            maxHp = event.tag;
            damage = event.series;
            this.feature = feature;
            this.characterStatus = characterStatus;
            this.attackerId = attackerId;
            this.magicFlag = magicFlag;
        }
    }

    private Mir2StruckEventDecoder() { }

    /**
     * Delphi layout: Recog=victim ID, Param=HP, Tag=MaxHP, Series=damage;
     * body=TMessageBodyWL{feature, character status, attacker ID, magic flag}.
     */
    public static Update decode(Mir2SessionResponse event) {
        if (event == null || event.ident != Mir2ProtocolMessageIds.SM_STRUCK) {
            throw new IllegalArgumentException("SM_STRUCK event is required");
        }
        if (event.recog <= 0 || event.param < 0 || event.tag < 0
                || event.param > event.tag || event.series < 0) {
            throw new IllegalArgumentException("SM_STRUCK contains invalid actor or HP values");
        }
        byte[] body = event.body.getBytes(StandardCharsets.ISO_8859_1);
        if (body.length < 16) {
            throw new IllegalArgumentException("SM_STRUCK requires a 16-byte TMessageBodyWL");
        }
        ByteBuffer fields = ByteBuffer.wrap(body).order(ByteOrder.LITTLE_ENDIAN);
        return new Update(event, fields.getInt(), fields.getInt(), fields.getInt(), fields.getInt());
    }
}
