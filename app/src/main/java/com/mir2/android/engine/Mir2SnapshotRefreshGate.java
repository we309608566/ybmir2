package com.mir2.android.engine;

/** Coalesces authoritative snapshot refreshes without losing in-flight changes. */
public final class Mir2SnapshotRefreshGate {
    private boolean pending;
    private boolean dirty;
    private long pendingSinceMs = -1L;

    /** Starts one request, or records a follow-up when a request is already pending. */
    public synchronized boolean begin() {
        return begin(System.nanoTime() / 1_000_000L);
    }

    /** Starts a request using the caller's monotonic clock (useful for deterministic tests). */
    public synchronized boolean begin(long nowMs) {
        if (pending) {
            dirty = true;
            return false;
        }
        pending = true;
        dirty = false;
        pendingSinceMs = nowMs;
        return true;
    }

    /** Releases a snapshot request whose response never arrived. */
    public synchronized boolean expire(long nowMs, long timeoutMs) {
        if (timeoutMs < 1) throw new IllegalArgumentException("timeout must be positive");
        if (!pending || nowMs - pendingSinceMs < timeoutMs) return false;
        pending = false;
        dirty = false;
        pendingSinceMs = -1L;
        return true;
    }

    /** Completes a request and reports whether another snapshot is needed. */
    public synchronized boolean complete() {
        pending = false;
        pendingSinceMs = -1L;
        boolean refreshAgain = dirty;
        dirty = false;
        return refreshAgain;
    }

    /** Releases a failed request and retries once if changes arrived while it was pending. */
    public synchronized boolean fail() {
        pending = false;
        pendingSinceMs = -1L;
        boolean retry = dirty;
        dirty = false;
        return retry;
    }

    public synchronized void reset() {
        pending = false;
        dirty = false;
        pendingSinceMs = -1L;
    }

    public synchronized boolean isPending() { return pending; }
}
