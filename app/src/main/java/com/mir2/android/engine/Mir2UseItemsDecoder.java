package com.mir2.android.engine;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Decodes Delphi SMSendUseItems: 13 fixed 10-byte equipment-slot records. */
public final class Mir2UseItemsDecoder {
    public static final int SLOT_COUNT = 13;
    public static final int RECORD_SIZE = 10;

    private Mir2UseItemsDecoder() { }

    public static List<Mir2BagItemsDecoder.Item> decode(Mir2SessionResponse event) {
        if (event == null || event.ident != Mir2ProtocolMessageIds.SM_SEND_USE_ITEMS) {
            throw new IllegalArgumentException("SM_SEND_USE_ITEMS event is required");
        }
        byte[] raw = event.body.getBytes(StandardCharsets.ISO_8859_1);
        if (raw.length < SLOT_COUNT * RECORD_SIZE) {
            throw new IllegalArgumentException("equipment snapshot is truncated");
        }
        ByteBuffer data = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);
        List<Mir2BagItemsDecoder.Item> result = new ArrayList<>();
        for (int slot = 0; slot < SLOT_COUNT; slot++) {
            int itemIndex = data.getShort() & 0xffff;
            int durability = data.getShort() & 0xffff;
            int maxDurability = data.getShort() & 0xffff;
            int makeIndex = data.getInt();
            if (itemIndex != 0) {
                result.add(new Mir2BagItemsDecoder.Item(slot, itemIndex,
                        durability, maxDurability, makeIndex));
            }
        }
        return Collections.unmodifiableList(result);
    }
}
