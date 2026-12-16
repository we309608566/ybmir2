package com.mir2.android.engine;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

/** Delphi EDcode.pas compatible 6-bit message/body and #...! transport framing. */
public final class Mir2ProtocolCodec {
    private Mir2ProtocolCodec() { }

    public static byte[] encode6Bit(byte[] source) {
        if (source == null || source.length == 0) return new byte[0];
        StringBuilder out = new StringBuilder((source.length * 4 + 2) / 3);
        int restCount = 0;
        int rest = 0;
        for (byte value : source) {
            int ch = value & 0xff;
            int made = (rest | (ch >>> (2 + restCount))) & 0x3f;
            rest = (((ch << (8 - (2 + restCount))) & 0xff) >>> 2) & 0x3f;
            restCount += 2;
            if (restCount < 6) out.append((char) (made + 0x3c));
            else {
                out.append((char) (made + 0x3c));
                out.append((char) (rest + 0x3c));
                restCount = 0;
                rest = 0;
            }
        }
        if (restCount > 0) out.append((char) (rest + 0x3c));
        return out.toString().getBytes(StandardCharsets.US_ASCII);
    }

    public static byte[] decode6Bit(byte[] source) {
        if (source == null || source.length == 0) return new byte[0];
        byte[] out = new byte[source.length];
        int bitPos = 2, madeBits = 0, outPos = 0, tmp = 0;
        int[] masks = {0, 0, 0xfc, 0xf8, 0xf0, 0xe0, 0xc0};
        for (byte value : source) {
            int ch = (value & 0xff) - 0x3c;
            if (ch < 0 || ch > 0x3f) throw new IllegalArgumentException("invalid 6-bit payload");
            if (outPos >= out.length) break;
            if (madeBits + 6 >= 8) {
                out[outPos++] = (byte) (tmp | ((ch & 0x3f) >>> (6 - bitPos)));
                madeBits = 0;
                if (bitPos < 6) bitPos += 2;
                else { bitPos = 2; continue; }
            }
            tmp = ((ch << bitPos) & 0xff) & masks[bitPos];
            madeBits += 8 - bitPos;
        }
        return java.util.Arrays.copyOf(out, outPos);
    }

    public static byte[] encodeMessage(int ident, int recog, int param, int tag, int series) {
        ByteBuffer data = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN);
        data.putInt(recog).putShort((short) ident).putShort((short) param)
                .putShort((short) tag).putShort((short) series);
        return encode6Bit(data.array());
    }

    public static int[] decodeMessage(byte[] encoded) {
        byte[] raw = decode6Bit(encoded);
        if (raw.length < 12) throw new IllegalArgumentException("incomplete TDefaultMessage");
        ByteBuffer data = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);
        return new int[]{data.getInt(), data.getShort() & 0xffff, data.getShort() & 0xffff,
                data.getShort() & 0xffff, data.getShort() & 0xffff};
    }

    public static byte[] encodeString(String value) {
        return encode6Bit(value.getBytes(StandardCharsets.UTF_8));
    }

    public static String decodeString(byte[] encoded) {
        return new String(decode6Bit(encoded), StandardCharsets.UTF_8);
    }

    public static byte[] clientFrame(byte[] encodedPayload, int sequence) {
        byte[] frame = new byte[encodedPayload.length + 3];
        frame[0] = '#';
        frame[1] = (byte) ('0' + (sequence % 10));
        System.arraycopy(encodedPayload, 0, frame, 2, encodedPayload.length);
        frame[frame.length - 1] = '!';
        return frame;
    }

    public static byte[] serverFrame(byte[] encodedPayload) {
        byte[] frame = new byte[encodedPayload.length + 2];
        frame[0] = '#';
        System.arraycopy(encodedPayload, 0, frame, 1, encodedPayload.length);
        frame[frame.length - 1] = '!';
        return frame;
    }

    public static byte[] framePayload(byte[] frame, boolean clientFrame) {
        if (frame == null || frame.length < (clientFrame ? 4 : 3)
                || frame[0] != '#' || frame[frame.length - 1] != '!') {
            throw new IllegalArgumentException("invalid MIR2 frame");
        }
        int start = clientFrame ? 2 : 1;
        return java.util.Arrays.copyOfRange(frame, start, frame.length - 1);
    }
}
