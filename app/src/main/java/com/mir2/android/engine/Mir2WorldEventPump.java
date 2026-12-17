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
        if (!running.compareAndSet(false, true)) return;
        worker = new Thread(this::runLoop, "mir2-rungate-events");
        worker.setDaemon(true);
        worker.start();
    }

    public boolean isRunning() {
        return running.get();
    }

    private void runLoop() {
        try {
            while (running.get()) {
                List<Mir2SessionResponse> received = session.pollServerEvents(pollTimeoutMs);
                if (!received.isEmpty()) {
                    List<Mir2SessionResponse> immutable =
                            Collections.unmodifiableList(new ArrayList<>(received));
                    callbackExecutor.execute(() -> {
                        if (running.get()) listener.onEvents(immutable);
                    });
                }
            }
        } catch (IOException | RuntimeException failure) {
            if (running.compareAndSet(true, false) && failure instanceof IOException) {
                IOException io = (IOException) failure;
                callbackExecutor.execute(() -> listener.onFailure(io));
            } else if (running.getAndSet(false)) {
                IOException wrapped = new IOException("RunGate event receiver failed", failure);
                callbackExecutor.execute(() -> listener.onFailure(wrapped));
            }
        } finally {
            running.set(false);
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
            current = worker;
            worker = null;
        }
        if (current != null && current != Thread.currentThread()) {
            current.interrupt();
            try {
                current.join(pollTimeoutMs + 250L);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
        }
    }
}
