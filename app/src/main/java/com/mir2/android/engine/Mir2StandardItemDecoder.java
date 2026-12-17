package com.mir2.android.engine;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** Decodes Delphi SM_STD_ITEMS item definitions (38-byte fixed record plus UTF-8 name). */
public final class Mir2StandardItemDecoder {
    public static final int MAX_DEFINITIONS = 8192;

    public static final class ItemDef {
        public final int index;
        public final int looks;
        public final int stdMode;
        public final int shape;
        public final int weight;
        public final int needLevel;
        public final int ac, acMax, mac, macMax, dc, dcMax, mc, mcMax, sc, scMax;
        public final long price;
        public final short source;
        public final int reserved, need, animationCount;
        public final String name;

        private ItemDef(int index, int looks, int stdMode, int shape, int weight, int needLevel,
                        int ac, int acMax, int mac, int macMax, int dc, int dcMax,
                        int mc, int mcMax, int sc, int scMax, long price, short source,
                        int reserved, int need, int animationCount, String name) {
            this.index=index; this.looks=looks; this.stdMode=stdMode; this.shape=shape;
            this.weight=weight; this.needLevel=needLevel; this.ac=ac; this.acMax=acMax;
            this.mac=mac; this.macMax=macMax; this.dc=dc; this.dcMax=dcMax;
            this.mc=mc; this.mcMax=mcMax; this.sc=sc; this.scMax=scMax; this.price=price;
            this.source=source; this.reserved=reserved; this.need=need;
            this.animationCount=animationCount; this.name=name;
        }
    }

    private Mir2StandardItemDecoder() { }

    public static Map<Integer, ItemDef> decode(Mir2SessionResponse event) {
        if (event == null || event.ident != Mir2ProtocolMessageIds.SM_STD_ITEMS) {
            throw new IllegalArgumentException("SM_STD_ITEMS event is required");
        }
        byte[] raw = event.body.getBytes(StandardCharsets.ISO_8859_1);
        if (raw.length < 2) throw new IllegalArgumentException("standard item list is missing its count");
        ByteBuffer data = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);
        int count = data.getShort() & 0xffff;
        if (count > MAX_DEFINITIONS) throw new IllegalArgumentException("standard item count exceeds limit");
        Map<Integer, ItemDef> result = new LinkedHashMap<>();
        int offset = 2;
        for (int i = 0; i < count; i++) {
            if (offset + 38 > raw.length) throw new IllegalArgumentException("truncated standard item record");
            int index = u16(raw, offset);
            int looks = u16(raw, offset + 2);
            int stdMode = u8(raw, offset + 4);
            int shape = u8(raw, offset + 5);
            int weight = u8(raw, offset + 6);
            int needLevel = u8(raw, offset + 7);
            int ac = u16(raw, offset + 8), acMax = u16(raw, offset + 10);
            int mac = u16(raw, offset + 12), macMax = u16(raw, offset + 14);
            int dc = u16(raw, offset + 16), dcMax = u16(raw, offset + 18);
            int mc = u16(raw, offset + 20), mcMax = u16(raw, offset + 22);
            int sc = u16(raw, offset + 24), scMax = u16(raw, offset + 26);
            long price = u32(raw, offset + 28);
            short source = (short) u16(raw, offset + 32);
            int reserved = u8(raw, offset + 34);
            int need = u8(raw, offset + 35);
            int animationCount = u8(raw, offset + 36);
            int nameLength = u8(raw, offset + 37);
            offset += 38;
            if (offset + nameLength > raw.length) {
                throw new IllegalArgumentException("standard item name exceeds packet");
            }
            String name = new String(raw, offset, nameLength, StandardCharsets.UTF_8);
            offset += nameLength;
            result.put(index, new ItemDef(index, looks, stdMode, shape, weight, needLevel,
                    ac, acMax, mac, macMax, dc, dcMax, mc, mcMax, sc, scMax,
                    price, source, reserved, need, animationCount, name));
        }
        return Collections.unmodifiableMap(result);
    }

    private static int u8(byte[] b, int o) { return b[o] & 0xff; }
    private static int u16(byte[] b, int o) {
        return (b[o] & 0xff) | ((b[o + 1] & 0xff) << 8);
    }
    private static long u32(byte[] b, int o) {
        return ((long) b[o] & 0xffL) | (((long) b[o + 1] & 0xffL) << 8)
                | (((long) b[o + 2] & 0xffL) << 16) | (((long) b[o + 3] & 0xffL) << 24);
    }
}
