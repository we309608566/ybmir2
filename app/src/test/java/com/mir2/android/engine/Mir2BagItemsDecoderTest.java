package com.mir2.android.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.Test;

public class Mir2BagItemsDecoderTest {
    @Test public void decodesTenByteBagSlotsAndStableSlotIndexes() {
        ByteBuffer body = ByteBuffer.allocate(22).order(ByteOrder.LITTLE_ENDIAN);
        body.putShort((short) 2);
        body.putShort((short) 17).putShort((short) 120).putShort((short) 200).putInt(0x10203040);
        body.putShort((short) 31).putShort((short) 80).putShort((short) 90).putInt(0x50607080);

        List<Mir2BagItemsDecoder.Item> items = Mir2BagItemsDecoder.decode(
                new Mir2SessionResponse(Mir2ProtocolMessageIds.SM_BAG_ITEMS, 2, 0, 0, 0,
                        new String(body.array(), StandardCharsets.ISO_8859_1)));

        assertEquals(2, items.size());
        assertEquals(0, items.get(0).slot);
        assertEquals(17, items.get(0).itemIndex);
        assertEquals(120, items.get(0).durability);
        assertEquals(200, items.get(0).maxDurability);
        assertEquals(0x10203040, items.get(0).makeIndex);
        assertEquals(1, items.get(1).slot);
        assertEquals(31, items.get(1).itemIndex);
        assertEquals(80, items.get(1).durability);
        assertEquals(90, items.get(1).maxDurability);
        assertEquals(0x50607080, items.get(1).makeIndex);
    }

    @Test public void acceptsAnEmptyAuthoritativeBag() {
        Mir2SessionResponse event = new Mir2SessionResponse(
                Mir2ProtocolMessageIds.SM_BAG_ITEMS, 0, 0, 0, 0,
                new String(new byte[]{0, 0}, StandardCharsets.ISO_8859_1));
        assertEquals(0, Mir2BagItemsDecoder.decode(event).size());
    }

    @Test public void rejectsWrongMessageTruncationAndExcessiveCount() {
        expectInvalid(new Mir2SessionResponse(200, 0, 0, 0, 0,
                new String(new byte[]{0, 0}, StandardCharsets.ISO_8859_1)));
        expectInvalid(new Mir2SessionResponse(Mir2ProtocolMessageIds.SM_BAG_ITEMS, 1, 0, 0, 0,
                new String(new byte[]{1, 0}, StandardCharsets.ISO_8859_1)));
        expectInvalid(new Mir2SessionResponse(Mir2ProtocolMessageIds.SM_BAG_ITEMS, 65, 0, 0, 0,
                new String(new byte[]{65, 0}, StandardCharsets.ISO_8859_1)));
    }

    private static void expectInvalid(Mir2SessionResponse event) {
        try {
            Mir2BagItemsDecoder.decode(event);
            fail("invalid bag snapshot must be rejected");
        } catch (IllegalArgumentException expected) {
            // expected
        }
    }
}
