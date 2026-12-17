package com.mir2.android.engine;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/** Decoded TDefaultMessage header plus its still-encoded optional body. */
public final class Mir2ProtocolPacket {
    public final int recog;
    public final int ident;
    public final int param;
    public final int tag;
    public final int series;
    private final byte[] encodedBody;

    private Mir2ProtocolPacket(int[] header, byte[] encodedBody) {
        this.recog = header[0];
        this.ident = header[1];
        this.param = header[2];
        this.tag = header[3];
        this.series = header[4];
        this.encodedBody = encodedBody;
    }

    /** Parses one frame payload after the outer #...! transport markers are removed. */
    public static Mir2ProtocolPacket decode(byte[] encodedPayload) {
        if (encodedPayload == null || encodedPayload.length < 16) {
            throw new IllegalArgumentException("MIR2 packet is shorter than TDefaultMessage");
        }
        int[] header = Mir2ProtocolCodec.decodeMessage(
                Arrays.copyOfRange(encodedPayload, 0, 16));
        byte[] body = Arrays.copyOfRange(encodedPayload, 16, encodedPayload.length);
        return new Mir2ProtocolPacket(header, body);
    }

    /** Returns the still-encoded body for Delphi messages that concatenate independently encoded records. */
    public byte[] encodedBodyBytes() {
        return Arrays.copyOf(encodedBody, encodedBody.length);
    }

    /** Returns a defensive copy of the decoded body; binary bodies remain binary. */
    public byte[] bodyBytes() {
        return Mir2ProtocolCodec.decode6Bit(encodedBody);
    }

    /** Convenience for protocol fields documented as UTF-8 strings. */
    public String bodyUtf8() {
        return new String(bodyBytes(), StandardCharsets.UTF_8);
    }
}
