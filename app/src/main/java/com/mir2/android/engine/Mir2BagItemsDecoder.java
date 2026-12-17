package com.mir2.android.engine;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Decodes the Delphi SMBagItems body: count:u16 followed by 10-byte bag slots. */
public final class Mir2BagItemsDecoder {
    public static final int MAX_ITEMS = 64;

    public static final class Item {
        public final int slot;
        public final int itemIndex;
        public final int durability;
        public final int maxDurability;
        public final int makeIndex;

        private Item(int slot, int itemIndex, int durability, int maxDurability, int makeIndex) {
            this.slot = slot;
            this.itemIndex = itemIndex;
            this.durability = durability;
            this.maxDurability = maxDurability;
            this.makeIndex = makeIndex;
        }
    }

    private Mir2BagItemsDecoder() { }

    public static List<Item> decode(Mir2SessionResponse event) {
        if (event == null || event.ident != Mir2ProtocolMessageIds.SM_BAG_ITEMS) {
            throw new IllegalArgumentException("SM_BAG_ITEMS event is required");
        }
        byte[] raw = event.body.getBytes(StandardCharsets.ISO_8859_1);
        if (raw.length < 2) throw new IllegalArgumentException("bag snapshot is missing its item count");
        ByteBuffer data = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);
        int count = data.getShort() & 0xffff;
        if (count > MAX_ITEMS) throw new IllegalArgumentException("bag item count exceeds client capacity");
        if (data.remaining() < count * 10) {
            throw new IllegalArgumentException("bag snapshot is truncated");
        }
        List<Item> result = new ArrayList<>(count);
        for (int slot = 0; slot < count; slot++) {
            int itemIndex = data.getShort() & 0xffff;
            int durability = data.getShort() & 0xffff;
            int maxDurability = data.getShort() & 0xffff;
            int makeIndex = data.getInt();
            result.add(new Item(slot, itemIndex, durability, maxDurability, makeIndex));
        }
        return Collections.unmodifiableList(result);
    }
}
