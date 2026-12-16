package com.mir2.android.engine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Converts arbitrary socket read chunks into complete MIR2 protocol packets. */
public final class Mir2TransportStream {
    private final Mir2FrameDecoder decoder;
    private final boolean clientFrames;

    /** Creates a stream for frames received by the client (unsequenced server frames). */
    public Mir2TransportStream() {
        this(false, Mir2FrameDecoder.DEFAULT_MAX_FRAME_BYTES);
    }

    /**
     * @param clientFrames true when consuming client-originated frames (#<digit>...!),
     *                     false when consuming server-originated frames (#...!)
     */
    public Mir2TransportStream(boolean clientFrames, int maxFrameBytes) {
        this.clientFrames = clientFrames;
        this.decoder = new Mir2FrameDecoder(maxFrameBytes);
    }

    /** Returns complete encoded payloads in wire order; incomplete frames remain buffered. */
    public synchronized List<byte[]> feed(byte[] socketBytes) {
        List<byte[]> frames = decoder.feed(socketBytes);
        if (frames.isEmpty()) return Collections.emptyList();
        List<byte[]> payloads = new ArrayList<>(frames.size());
        for (byte[] frame : frames) {
            if (clientFrames && (frame.length < 4 || frame[1] < '0' || frame[1] > '9')) {
                throw new IllegalArgumentException("client MIR2 frame has an invalid sequence digit");
            }
            payloads.add(Mir2ProtocolCodec.framePayload(frame, clientFrames));
        }
        return payloads;
    }

    /** Decodes every complete frame into a typed TDefaultMessage packet in wire order. */
    public synchronized List<Mir2ProtocolPacket> feedPackets(byte[] socketBytes) {
        List<byte[]> payloads = feed(socketBytes);
        if (payloads.isEmpty()) return Collections.emptyList();
        List<Mir2ProtocolPacket> packets = new ArrayList<>(payloads.size());
        for (byte[] payload : payloads) packets.add(Mir2ProtocolPacket.decode(payload));
        return packets;
    }

    public synchronized int bufferedByteCount() {
        return decoder.bufferedByteCount();
    }

    public synchronized void reset() {
        decoder.reset();
    }
}
