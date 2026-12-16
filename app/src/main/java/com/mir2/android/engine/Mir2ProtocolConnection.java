package com.mir2.android.engine;

import java.util.Collections;
import java.util.List;

/**
 * Stateful wire-protocol endpoint shared by the local adapter and a future TCP gate.
 * Socket ownership, retries and timeouts remain the caller's responsibility.
 */
public final class Mir2ProtocolConnection {
    private final Mir2TransportStream incoming = new Mir2TransportStream();
    private int nextSequence = 1;

    /** Encodes a CM message header and optional already-encoded 6-bit body as one client frame. */
    public synchronized byte[] encodeRequest(int ident, int recog, int param, int tag,
                                             int series, byte[] encodedBody) {
        byte[] header = Mir2ProtocolCodec.encodeMessage(ident, recog, param, tag, series);
        byte[] body = encodedBody == null ? new byte[0] : encodedBody;
        byte[] payload = new byte[header.length + body.length];
        System.arraycopy(header, 0, payload, 0, header.length);
        System.arraycopy(body, 0, payload, header.length, body.length);
        byte[] frame = Mir2ProtocolCodec.clientFrame(payload, nextSequence);
        nextSequence = nextSequence == 9 ? 1 : nextSequence + 1;
        return frame;
    }

    /**
     * Frames a raw Delphi client message that has no TDefaultMessage header
     * (used by the original RunLogin handshake).
     */
    public synchronized byte[] encodeRawRequest(byte[] encodedPayload) {
        byte[] payload = encodedPayload == null ? new byte[0] : encodedPayload;
        byte[] frame = Mir2ProtocolCodec.clientFrame(payload, nextSequence);
        nextSequence = nextSequence == 9 ? 1 : nextSequence + 1;
        return frame;
    }

    /** Accepts arbitrary TCP read chunks and returns all complete server messages in wire order. */
    public synchronized List<Mir2ProtocolPacket> receive(byte[] socketBytes) {
        if (socketBytes == null || socketBytes.length == 0) return Collections.emptyList();
        return incoming.feedPackets(socketBytes);
    }

    /** Starts a fresh connection: sequence numbering and partial receive state are reset. */
    public synchronized void reset() {
        nextSequence = 1;
        incoming.reset();
    }
}
