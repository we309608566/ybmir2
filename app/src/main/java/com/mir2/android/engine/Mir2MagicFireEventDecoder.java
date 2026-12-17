package com.mir2.android.engine;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

/** Decodes the original SM_MAGICFIRE header fields and its packed target-recognition body. */
public final class Mir2MagicFireEventDecoder {
    public static final class Event {
        public final int casterId;
        public final int effectType;
        public final int effectNumber;
        public final int targetX;
        public final int targetY;
        public final int targetId;

        private Event(Mir2SessionResponse message, int targetId) {
            casterId = message.recog;
            effectType = message.series & 0xff;
            effectNumber = (message.series >>> 8) & 0xff;
            targetX = message.param;
            targetY = message.tag;
            this.targetId = targetId;
        }
    }

    private Mir2MagicFireEventDecoder() { }

    /** Returns null for packets other than SM_MAGICFIRE. */
    public static Event decode(Mir2SessionResponse message) {
        if (message == null) throw new IllegalArgumentException("message is required");
        if (message.ident != Mir2ProtocolMessageIds.SM_MAGIC_FIRE) return null;
        byte[] body = message.body.getBytes(StandardCharsets.ISO_8859_1);
        if (body.length < 4) {
            throw new IllegalArgumentException("SM_MAGICFIRE requires a 4-byte target recognition");
        }
        int targetId = ByteBuffer.wrap(body).order(ByteOrder.LITTLE_ENDIAN).getInt();
        return new Event(message, targetId);
    }
}
