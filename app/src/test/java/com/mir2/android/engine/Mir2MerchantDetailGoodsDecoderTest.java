package com.mir2.android.engine;

import static org.junit.Assert.assertEquals;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import org.junit.Test;

public class Mir2MerchantDetailGoodsDecoderTest {
    @Test public void decodesSixBitEncodedSeventyThreeByteClientItem() {
        ByteBuffer raw = ByteBuffer.allocate(73).order(ByteOrder.LITTLE_ENDIAN);
        raw.put("红药水".getBytes(StandardCharsets.UTF_8));
        raw.position(27);
        raw.putShort((short) 321);
        raw.putInt(500);
        raw.position(65);
        raw.putInt(0x12345678).putShort((short) 90).putShort((short) 100);
        String encoded = new String(Mir2ProtocolCodec.encode6Bit(raw.array()), StandardCharsets.US_ASCII);

        Mir2MerchantDetailGoodsDecoder.Good good =
                Mir2MerchantDetailGoodsDecoder.decode(encoded + "/").get(0);

        assertEquals("红药水", good.name);
        assertEquals(321, good.looks);
        assertEquals(500L, good.price);
        assertEquals(0x12345678, good.makeIndex);
        assertEquals(90, good.durability);
        assertEquals(100, good.maxDurability);
    }

    @Test public void acceptsEmptyListAndRejectsTruncatedClientItem() {
        assertEquals(0, Mir2MerchantDetailGoodsDecoder.decode("").size());
        try {
            Mir2MerchantDetailGoodsDecoder.decode("abc");
            throw new AssertionError("truncated item must be rejected");
        } catch (IllegalArgumentException expected) {
            // expected
        }
    }
}
