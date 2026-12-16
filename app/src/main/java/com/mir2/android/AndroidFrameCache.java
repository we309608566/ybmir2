package com.mir2.android;

import android.graphics.Bitmap;

import com.mir2.android.engine.WzlWzxLibrary;

import java.io.Closeable;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/** Bounded LRU of Android bitmaps created from immutable decoded WZL frames. */
public final class AndroidFrameCache implements Closeable {
    private final long maxBytes;
    private final LinkedHashMap<WzlWzxLibrary.Frame, Bitmap> bitmaps =
            new LinkedHashMap<>(64, 0.75f, true);
    private long cachedBytes;
    private boolean closed;

    public AndroidFrameCache(long maxBytes) {
        if (maxBytes < 1) throw new IllegalArgumentException("bitmap cache size must be positive");
        this.maxBytes = maxBytes;
    }

    public synchronized Bitmap bitmapFor(WzlWzxLibrary.Frame frame) {
        if (frame == null) throw new IllegalArgumentException("frame is required");
        if (closed) throw new IllegalStateException("bitmap cache is closed");
        Bitmap cached = bitmaps.get(frame);
        if (cached != null) {
            if (!cached.isRecycled()) return cached;
            // A stale recycled entry must be removed before replacement, otherwise
            // the LRU byte counter charges the same frame twice.
            bitmaps.remove(frame);
            cachedBytes -= (long) frame.width * frame.height * 4L;
            if (cachedBytes < 0) cachedBytes = 0;
        }

        int[] pixels = frame.pixels();
        Bitmap created = Bitmap.createBitmap(pixels, frame.width, frame.height, Bitmap.Config.ARGB_8888);
        long bytes = (long) frame.width * frame.height * 4L;
        if (bytes <= maxBytes) {
            bitmaps.put(frame, created);
            cachedBytes += bytes;
            evictIfNeeded();
        }
        return created;
    }

    private void evictIfNeeded() {
        Iterator<Map.Entry<WzlWzxLibrary.Frame, Bitmap>> iterator = bitmaps.entrySet().iterator();
        while (cachedBytes > maxBytes && iterator.hasNext()) {
            Map.Entry<WzlWzxLibrary.Frame, Bitmap> eldest = iterator.next();
            cachedBytes -= (long) eldest.getKey().width * eldest.getKey().height * 4L;
            if (!eldest.getValue().isRecycled()) eldest.getValue().recycle();
            iterator.remove();
        }
    }

    public synchronized int size() { return bitmaps.size(); }
    public synchronized long cachedBytes() { return cachedBytes; }
    public synchronized boolean isClosed() { return closed; }

    @Override public synchronized void close() {
        if (closed) return;
        closed = true;
        for (Bitmap bitmap : bitmaps.values()) {
            if (!bitmap.isRecycled()) bitmap.recycle();
        }
        bitmaps.clear();
        cachedBytes = 0;
    }
}
