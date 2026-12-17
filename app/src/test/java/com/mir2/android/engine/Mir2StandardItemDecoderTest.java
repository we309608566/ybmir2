package com.mir2.android.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.Test;

public class Mir2StandardItemDecoderTest {
    @Test public void decodesFixedStatsAndVariableUtf8Name() {
        byte[] name = "药水".getBytes(StandardCharsets.UTF_8);
        ByteBuffer body = ByteBuffer.allocate(2 + 38 + name.length).order(ByteOrder.LITTLE_ENDIAN);
        body.putShort((short) 1);
        body.putShort((short) 17).putShort((short) 33);
        body.put((byte) 1).put((byte) 2).put((byte) 3).put((byte) 4);
        body.putShort((short) 5).putShort((short) 6);
        body.putShort((short) 7).putShort((short) 8);
        body.putShort((short) 9).putShort((short) 10);
        body.putShort((short) 11).putShort((short) 12);
        body.putShort((short) 13).putShort((short) 14);
        body.putInt(1500).putShort((short) -2);
        body.put((byte) 1).put((byte) 0).put((byte) 4).put((byte) name.length);
        body.put(name);

        Map<Integer, Mir2StandardItemDecoder.ItemDef> defs = Mir2StandardItemDecoder.decode(
                new Mir2SessionResponse(Mir2ProtocolMessageIds.SM_STD_ITEMS, 1, 0, 0, 0,
                        new String(body.array(), StandardCharsets.ISO_8859_1)));

        assertEquals(1, defs.size());
        Mir2StandardItemDecoder.ItemDef item = defs.get(17);
        assertEquals(33, item.looks);
        assertEquals(1, item.stdMode);
        assertEquals(5, item.ac);
        assertEquals(14, item.scMax);
        assertEquals(1500L, item.price);
        assertEquals(-2, item.source);
        assertEquals(4, item.animationCount);
        assertEquals("药水", item.name);
    }

    @Test public void rejectsWrongMessageAndTruncatedDefinition() {
        expectInvalid(new Mir2SessionResponse(201, 1, 0, 0, 0, ""));
        expectInvalid(new Mir2SessionResponse(Mir2ProtocolMessageIds.SM_STD_ITEMS, 1, 0, 0, 0,
                new String(new byte[]{1, 0, 1}, StandardCharsets.ISO_8859_1)));
    }

    private static void expectInvalid(Mir2SessionResponse event) {
        try {
            Mir2StandardItemDecoder.decode(event);
            fail("invalid standard item packet must be rejected");
        } catch (IllegalArgumentException expected) {
            // expected
        }
    }
}
