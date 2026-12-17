package com.mir2.android.engine;

import static org.junit.Assert.assertEquals;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.Test;

public class Mir2UseItemsDecoderTest {
    @Test public void decodesThirteenEquipmentSlotsAndSkipsEmptySlots() {
        ByteBuffer body = ByteBuffer.allocate(Mir2UseItemsDecoder.SLOT_COUNT
                * Mir2UseItemsDecoder.RECORD_SIZE).order(ByteOrder.LITTLE_ENDIAN);
        for (int slot = 0; slot < Mir2UseItemsDecoder.SLOT_COUNT; slot++) {
            if (slot == 3 || slot == 8) {
                body.putShort((short) (slot == 3 ? 17 : 31));
                body.putShort((short) 80).putShort((short) 100).putInt(5000 + slot);
            } else {
                body.putShort((short) 0).putShort((short) 0).putShort((short) 0).putInt(0);
            }
        }

        List<Mir2BagItemsDecoder.Item> equipped = Mir2UseItemsDecoder.decode(
                new Mir2SessionResponse(Mir2ProtocolMessageIds.SM_SEND_USE_ITEMS, 0, 0, 0, 0,
                        new String(body.array(), StandardCharsets.ISO_8859_1)));

        assertEquals(2, equipped.size());
        assertEquals(3, equipped.get(0).slot);
        assertEquals(17, equipped.get(0).itemIndex);
        assertEquals(5003, equipped.get(0).makeIndex);
        assertEquals(8, equipped.get(1).slot);
        assertEquals(31, equipped.get(1).itemIndex);
        assertEquals(5008, equipped.get(1).makeIndex);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsTruncatedEquipmentSnapshot() {
        Mir2UseItemsDecoder.decode(new Mir2SessionResponse(
                Mir2ProtocolMessageIds.SM_SEND_USE_ITEMS, 0, 0, 0, 0, "short"));
    }
}
