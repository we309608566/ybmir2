package com.mir2.android.engine;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

/** Decodes Delphi SM_MAGICFIRE and the body-less packed RunGate variant. */
public final class Mir2MagicFireEventDecoder {
    public static final class Event {
        public final int casterId;
        public final int effectType;
        public final int effectNumber;
        public final int targetX;
        public final int targetY;
        public final int targetId;
        public final boolean delphiBodyLayout;

        private Event(int casterId, int effectType, int effectNumber,
                      int targetX, int targetY, int targetId, boolean delphiBodyLayout) {
            this.casterId = casterId;
            this.effectType = effectType;
            this.effectNumber = effectNumber;
            this.targetX = targetX;
            this.targetY = targetY;
            this.targetId = targetId;
            this.delphiBodyLayout = delphiBodyLayout;
        }

        /** Normalizes Delphi TMagicType values to the scene effect renderer's type table. */
        public int renderEffectType() {
            if (!delphiBodyLayout) return effectType;
            switch (effectType) {
                case 0: return 12; // mtReady
                case 1: return 1;  // mtFly
                case 2: return 0;  // mtExplosion
                case 3: return 3;  // mtFlyAxe
                case 4: return 4;  // mtFireWind (no standalone sprite)
                case 5: return 5;  // mtFireGun
                case 6: return 6;  // mtLightingThunder
                case 7: return 7;  // mtThunder
                case 8: return 8;  // mtExploBujauk
                case 9: return 9;  // mtBujaukGroundEffect
                case 10: return 4; // mtKyulKai (no standalone sprite)
                case 11: return 11; // mtFlyArrow
                case 12: return 4; // mt12 has no NewMagic branch
                case 13: return 15; // mt13 uses the special WMon21/WMon22 effect path
                case 14: return 13; // mt14 thunder effect
                case 15: return 14; // mt15 flying bug
                default: return 4;
            }
        }
    }

    private Mir2MagicFireEventDecoder() { }

    /** Returns null for packets other than SM_MAGICFIRE. */
    public static Event decode(Mir2SessionResponse message) {
        if (message == null) throw new IllegalArgumentException("message is required");
        if (message.ident != Mir2ProtocolMessageIds.SM_MAGIC_FIRE) return null;
        byte[] body = message.body.getBytes(StandardCharsets.ISO_8859_1);
        if (body.length >= 4) {
            int bodyValue = ByteBuffer.wrap(body).order(ByteOrder.LITTLE_ENDIAN).getInt();
            // Delphi TActor.ProcHurryMsg uses Tag as TMagicType and Series as
            // EffectNumber. The body-less/packed RunGate dialect instead packs
            // type/number into Series and uses Param/Tag as target coordinates.
            boolean packedSeries = (message.series >>> 8) != 0 || message.tag > 16;
            if (packedSeries) {
                return new Event(message.recog, message.series & 0xff,
                        (message.series >>> 8) & 0xff,
                        message.param, message.tag, bodyValue, false);
            }
            return new Event(message.recog, message.tag, message.series,
                    bodyValue, 0, message.param, true);
        }
        if (body.length != 0) {
            throw new IllegalArgumentException(
                    "SM_MAGICFIRE body must be empty or contain a packed Delphi integer");
        }
        // The body-less RunGate variant packs type/effect number into Series and
        // uses Param/Tag as target map coordinates.
        return new Event(message.recog, message.series & 0xff,
                (message.series >>> 8) & 0xff, message.param, message.tag, 0, false);
    }
}
