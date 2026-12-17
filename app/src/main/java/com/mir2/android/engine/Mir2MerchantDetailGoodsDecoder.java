package com.mir2.android.engine;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Decodes Delphi SM_SENDDETAILGOODSLIST: slash-separated 6-bit TClientItem records (73 bytes). */
public final class Mir2MerchantDetailGoodsDecoder {
    public static final int CLIENT_ITEM_BYTES = 73;

    public static final class Good {
        public final String name;
        public final int looks;
        public final long price;
        public final int makeIndex;
        public final int durability;
        public final int maxDurability;

        private Good(String name, int looks, long price, int makeIndex, int durability, int maxDurability) {
            this.name = name;
            this.looks = looks;
            this.price = price;
            this.makeIndex = makeIndex;
            this.durability = durability;
            this.maxDurability = maxDurability;
        }
    }

    private Mir2MerchantDetailGoodsDecoder() { }

    public static List<Good> decode(String body) {
        if (body == null || body.isEmpty()) return Collections.emptyList();
        List<Good> result = new ArrayList<>();
        for (String segment : body.split("/", -1)) {
            if (segment.isEmpty()) break;
            byte[] raw = Mir2ProtocolCodec.decode6Bit(segment.getBytes(StandardCharsets.US_ASCII));
            if (raw.length < CLIENT_ITEM_BYTES) {
                throw new IllegalArgumentException("truncated Delphi TClientItem in merchant detail list");
            }
            ByteBuffer data = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);
            byte[] nameBytes = new byte[20];
            data.get(nameBytes);
            int end = 0;
            while (end < nameBytes.length && nameBytes[end] != 0) end++;
            String name = new String(nameBytes, 0, end, StandardCharsets.UTF_8);
            data.position(27);
            int looks = data.getShort() & 0xffff;
            long price = Integer.toUnsignedLong(data.getInt());
            data.position(65);
            int makeIndex = data.getInt();
            int durability = data.getShort() & 0xffff;
            int maxDurability = data.getShort() & 0xffff;
            result.add(new Good(name, looks, price, makeIndex, durability, maxDurability));
        }
        return Collections.unmodifiableList(result);
    }
}
