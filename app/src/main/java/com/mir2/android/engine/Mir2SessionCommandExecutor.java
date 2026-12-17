package com.mir2.android.engine;

import java.util.concurrent.Callable;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Serial worker for blocking gate/session commands.
 *
 * A session owns one ordered protocol stream, so commands must not race each
 * other. Results are dispatched through the caller-provided callback executor
 * (normally View.post / the Android main thread).
 */
public final class Mir2SessionCommandExecutor implements AutoCloseable {
    public interface Callback<T> {
        void onComplete(T value, Exception failure);
    }

    private final AtomicBoolean closed = new AtomicBoolean();
    private final ExecutorService worker;

    public Mir2SessionCommandExecutor() {
        ThreadFactory factory = runnable -> {
            Thread thread = new Thread(runnable, "mir2-session-io");
            thread.setDaemon(true);
            return thread;
        };
        worker = Executors.newSingleThreadExecutor(factory);
    }

    /**
     * Enqueues one blocking command. The callback is skipped after close so a
     * detached Activity/View is never updated by a late network response.
     */
    public <T> Future<?> submit(Callable<T> command, Executor callbackExecutor,
                                Callback<T> callback) {
        if (command == null || callbackExecutor == null || callback == null) {
            throw new IllegalArgumentException("command, callback executor and callback are required");
        }
        if (closed.get()) throw new IllegalStateException("session command executor is closed");
        return worker.submit(() -> {
            T value = null;
            Exception failure = null;
            try {
                value = command.call();
            } catch (Exception error) {
                failure = error;
            }
            final T completedValue = value;
            final Exception completedFailure = failure;
            if (!closed.get()) {
                callbackExecutor.execute(() -> {
                    if (!closed.get()) callback.onComplete(completedValue, completedFailure);
                });
            }
        });
    }

    public boolean isClosed() {
        return closed.get();
    }

    @Override public void close() {
        if (closed.compareAndSet(false, true)) worker.shutdownNow();
    }
}
