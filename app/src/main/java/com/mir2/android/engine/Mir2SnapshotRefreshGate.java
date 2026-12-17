package com.mir2.android.engine;

/** Coalesces authoritative snapshot refreshes without losing in-flight changes. */
public final class Mir2SnapshotRefreshGate {
    private boolean pending;
    private boolean dirty;

    /** Starts one request, or records a follow-up when a request is already pending. */
    public synchronized boolean begin() {
        if (pending) {
            dirty = true;
            return false;
        }
        pending = true;
        dirty = false;
        return true;
    }

    /** Completes a request and reports whether another snapshot is needed. */
    public synchronized boolean complete() {
        pending = false;
        boolean refreshAgain = dirty;
        dirty = false;
        return refreshAgain;
    }

    /** Releases a failed request and retries once if changes arrived while it was pending. */
    public synchronized boolean fail() {
        pending = false;
        boolean retry = dirty;
        dirty = false;
        return retry;
    }

    public synchronized void reset() {
        pending = false;
        dirty = false;
    }

    public synchronized boolean isPending() { return pending; }
}
