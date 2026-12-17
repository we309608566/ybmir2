package com.mir2.android.engine;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Decodes the Delphi SMSendMyMagic payload supplied by RunGate. */
public final class Mir2LearnedMagicDecoder {
    public static final class Magic {
        public final int id;
        public final int level;
        public final int key;
        public final int iconIndex;
        public final int currentTraining;
        public final int maximumTraining;
        public final String name;

        private Magic(int id, int level, int key, int iconIndex,
                      int currentTraining, int maximumTraining, String name) {
            this.id = id;
            this.level = level;
            this.key = key;
            this.iconIndex = iconIndex;
            this.currentTraining = currentTraining;
            this.maximumTraining = maximumTraining;
            this.name = name;
        }
    }

    private Mir2LearnedMagicDecoder() { }

    public static List<Magic> decode(String payload) {
        byte[] bytes = payload == null ? new byte[0]
                : payload.getBytes(StandardCharsets.ISO_8859_1);
        if (bytes.length < 2) {
            throw new IllegalArgumentException("SM_SENDMYMAGIC requires a 2-byte count");
        }
        ByteBuffer data = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        int count = data.getShort() & 0xffff;
        if (count > 128) throw new IllegalArgumentException("SM_SENDMYMAGIC count exceeds 128");
        List<Magic> result = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            if (data.remaining() < 11) {
                throw new IllegalArgumentException("truncated SM_SENDMYMAGIC record " + i);
            }
            int id = data.getShort() & 0xffff;
            int level = data.get() & 0xff;
            int key = data.get() & 0xff;
            int icon = data.getShort() & 0xffff;
            int current = data.getShort() & 0xffff;
            int maximum = data.getShort() & 0xffff;
            int nameLength = data.get() & 0xff;
            if (data.remaining() < nameLength) {
                throw new IllegalArgumentException("truncated SM_SENDMYMAGIC name " + i);
            }
            byte[] name = new byte[nameLength];
            data.get(name);
            result.add(new Magic(id, level, key, icon, current, maximum,
                    new String(name, StandardCharsets.UTF_8)));
        }
        return Collections.unmodifiableList(result);
    }
}
