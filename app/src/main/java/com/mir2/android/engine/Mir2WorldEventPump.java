package com.mir2.android.engine;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Worker-thread receiver for unsolicited RunGate messages.
 *
 * The pump deliberately transports decoded session messages without assigning
 * undocumented packet identifiers to game entities. The scene/UI layer handles
 * only message types whose semantics are known from the client protocol.
 */
public final class Mir2WorldEventPump implements AutoCloseable {
    public interface Listener {
        void onEvents(List<Mir2SessionResponse> events);
        void onFailure(IOException failure);
    }

    private final Mir2MockLoginSession session;
    private final Executor callbackExecutor;
    private final Listener listener;
    private final int pollTimeoutMs;
    private final AtomicBoolean running = new AtomicBoolean();
    private Thread worker;
    private boolean stopping;
    private long generation;

    public Mir2WorldEventPump(Mir2MockLoginSession session, Executor callbackExecutor,
                              Listener listener, int pollTimeoutMs) {
        if (session == null || callbackExecutor == null || listener == null) {
            throw new IllegalArgumentException("session, callback executor and listener are required");
        }
        if (pollTimeoutMs < 10 || pollTimeoutMs > 1000) {
            throw new IllegalArgumentException("world event poll timeout must be in 10..1000 ms");
        }
        this.session = session;
        this.callbackExecutor = callbackExecutor;
        this.listener = listener;
        this.pollTimeoutMs = pollTimeoutMs;
    }

    /** Starts one daemon receiver; repeated starts while active are harmless. */
    public synchronized void start() {
        if (stopping || running.get() || (worker != null && worker.isAlive())) return;
        if (worker != null) worker = null;
        final long runGeneration = ++generation;
        running.set(true);
        worker = new Thread(() -> runLoop(runGeneration), "mir2-rungate-events");
        worker.setDaemon(true);
        worker.start();
    }

    public boolean isRunning() {
        return running.get();
    }

    private synchronized boolean isGenerationCurrent(long expectedGeneration) {
        return generation == expectedGeneration && !stopping;
    }

    private void runLoop(final long runGeneration) {
        try {
            while (running.get()) {
                List<Mir2SessionResponse> received = session.pollServerEvents(pollTimeoutMs);
                if (received == null) {
                    throw new IOException("RunGate event poll returned a null event list");
                }
                if (!received.isEmpty()) {
                    List<Mir2SessionResponse> immutable =
                            Collections.unmodifiableList(new ArrayList<>(received));
                    callbackExecutor.execute(() -> {
                        if (isGenerationCurrent(runGeneration) && running.get()) {
                            listener.onEvents(immutable);
                        }
                    });
                } else {
                    // Avoid a hot loop for backends that complete empty polls immediately.
                    // A short yield is negligible after a normal socket timeout.
                    try {
                        Thread.sleep(Math.min(10, pollTimeoutMs));
                    } catch (InterruptedException stopped) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }
        } catch (IOException failure) {
            if (running.compareAndSet(true, false)) {
                callbackExecutor.execute(() -> {
                    if (isGenerationCurrent(runGeneration)) listener.onFailure(failure);
                });
            }
        } catch (RuntimeException failure) {
            if (running.compareAndSet(true, false)) {
                IOException wrapped = new IOException("RunGate event receiver failed", failure);
                callbackExecutor.execute(() -> {
                    if (isGenerationCurrent(runGeneration)) listener.onFailure(wrapped);
                });
            }
        } finally {
            running.set(false);
            synchronized (this) {
                if (worker == Thread.currentThread()) {
                    worker = null;
                    stopping = false;
                }
            }
        }
    }

    /**
     * Stops polling and waits briefly for the bounded socket read to finish.
     * The transport poll timeout caps the normal shutdown delay.
     */
    @Override public void close() {
        Thread current;
        synchronized (this) {
            running.set(false);
            generation++; // Invalidate callbacks already queued for the old receiver.
            current = worker;
            if (current == null) {
                stopping = false;
                return;
            }
            stopping = true;
        }
        if (current == Thread.currentThread()) return;
        current.interrupt();
        try {
            current.join(pollTimeoutMs + 250L);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
        synchronized (this) {
            if (worker == current && !current.isAlive()) worker = null;
            if (worker == null) stopping = false;
        }
    }
}
