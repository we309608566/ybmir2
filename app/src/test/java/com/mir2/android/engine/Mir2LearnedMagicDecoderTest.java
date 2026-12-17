package com.mir2.android.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.Test;

public class Mir2LearnedMagicDecoderTest {
    @Test public void decodesLearnedMagicIdsLevelsAndNames() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort((short) 2).array());
        writeMagic(out, 26, 3, 4, 108, 250, 500, "烈火剑法");
        writeMagic(out, 1, 2, 5, 12, 100, 200, "火球术");

        List<Mir2LearnedMagicDecoder.Magic> magics = Mir2LearnedMagicDecoder.decode(
                new String(out.toByteArray(), StandardCharsets.ISO_8859_1));

        assertEquals(2, magics.size());
        assertEquals(26, magics.get(0).id);
        assertEquals(3, magics.get(0).level);
        assertEquals(4, magics.get(0).key);
        assertEquals(108, magics.get(0).iconIndex);
        assertEquals(250, magics.get(0).currentTraining);
        assertEquals(500, magics.get(0).maximumTraining);
        assertEquals("烈火剑法", magics.get(0).name);
        assertEquals("火球术", magics.get(1).name);
    }

    @Test public void rejectsTruncatedAndExcessiveMagicLists() throws Exception {
        assertThrows(IllegalArgumentException.class, () ->
                Mir2LearnedMagicDecoder.decode(new String(new byte[] {1}, StandardCharsets.ISO_8859_1)));
        assertThrows(IllegalArgumentException.class, () ->
                Mir2LearnedMagicDecoder.decode(new String(new byte[] {(byte) 129, 0},
                        StandardCharsets.ISO_8859_1)));
        byte[] truncated = ByteBuffer.allocate(14).order(ByteOrder.LITTLE_ENDIAN)
                .putShort((short) 1).putShort((short) 26).put((byte) 1).put((byte) 0)
                .putShort((short) 2).putShort((short) 0).putShort((short) 0).put((byte) 3)
                .put((byte) 65).array();
        assertThrows(IllegalArgumentException.class, () ->
                Mir2LearnedMagicDecoder.decode(new String(truncated, StandardCharsets.ISO_8859_1)));
    }

    private static void writeMagic(ByteArrayOutputStream out, int id, int level, int key,
                                   int icon, int current, int maximum, String name) throws Exception {
        byte[] encodedName = name.getBytes(StandardCharsets.UTF_8);
        out.write(ByteBuffer.allocate(11).order(ByteOrder.LITTLE_ENDIAN)
                .putShort((short) id).put((byte) level).put((byte) key)
                .putShort((short) icon).putShort((short) current)
                .putShort((short) maximum).put((byte) encodedName.length).array());
        out.write(encodedName);
    }
}
