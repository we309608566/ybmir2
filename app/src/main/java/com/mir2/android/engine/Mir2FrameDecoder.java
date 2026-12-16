package com.mir2.android.engine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Incremental decoder for MIR2 #...! transport frames.
 *
 * Socket reads are not message boundaries: one read may contain a partial
 * frame or several frames. This decoder retains only the unfinished frame
 * and imposes a hard size limit on untrusted network input.
 */
public final class Mir2FrameDecoder {
    public static final int DEFAULT_MAX_FRAME_BYTES = 64 * 1024;

    private final int maxFrameBytes;
    private final byte[] pending;
    private int pendingSize;
    private boolean collecting;

    public Mir2FrameDecoder() {
        this(DEFAULT_MAX_FRAME_BYTES);
    }

    public Mir2FrameDecoder(int maxFrameBytes) {
        if (maxFrameBytes < 3) {
            throw new IllegalArgumentException("maximum frame size must be at least 3 bytes");
        }
        this.maxFrameBytes = maxFrameBytes;
        this.pending = new byte[maxFrameBytes];
    }

    /**
     * Adds arbitrary socket bytes and returns every complete frame in order.
     * Bytes outside a frame are ignored. A new '#' safely resynchronizes a
     * damaged/incomplete frame because encoded payload bytes never contain it.
     */
    public synchronized List<byte[]> feed(byte[] input) {
        if (input == null || input.length == 0) return Collections.emptyList();
        List<byte[]> frames = new ArrayList<>();
        for (byte value : input) {
            if (value == '#') {
                pending[0] = value;
                pendingSize = 1;
                collecting = true;
                continue;
            }
            if (!collecting) continue;

            if (pendingSize >= maxFrameBytes) {
                pendingSize = 0;
                collecting = false;
                continue;
            }
            pending[pendingSize++] = value;
            if (value == '!') {
                byte[] frame = new byte[pendingSize];
                System.arraycopy(pending, 0, frame, 0, pendingSize);
                frames.add(frame);
                pendingSize = 0;
                collecting = false;
            }
        }
        return frames;
    }

    public synchronized int bufferedByteCount() {
        return pendingSize;
    }

    public synchronized void reset() {
        pendingSize = 0;
        collecting = false;
    }

    public int maxFrameBytes() {
        return maxFrameBytes;
    }
}
