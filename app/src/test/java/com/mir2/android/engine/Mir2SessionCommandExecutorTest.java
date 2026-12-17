package com.mir2.android.engine;

import org.junit.Test;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.Assert.*;

public class Mir2SessionCommandExecutorTest {
    @Test public void runsCommandsOnWorkerAndReturnsResultThroughCallbackExecutor() throws Exception {
        Mir2SessionCommandExecutor commands = new Mir2SessionCommandExecutor();
        CountDownLatch completed = new CountDownLatch(1);
        AtomicReference<String> result = new AtomicReference<>();
        AtomicReference<String> workerName = new AtomicReference<>();
        Executor directCallback = Runnable::run;

        commands.submit(() -> {
            workerName.set(Thread.currentThread().getName());
            return "ok";
        }, directCallback, (value, failure) -> {
            assertNull(failure);
            result.set(value);
            completed.countDown();
        });

        assertTrue(completed.await(2, TimeUnit.SECONDS));
        assertEquals("ok", result.get());
        assertEquals("mir2-session-io", workerName.get());
        commands.close();
    }

    @Test public void reportsCommandFailureWithoutKillingSerialWorker() throws Exception {
        Mir2SessionCommandExecutor commands = new Mir2SessionCommandExecutor();
        CountDownLatch completed = new CountDownLatch(2);
        AtomicReference<Exception> failure = new AtomicReference<>();
        AtomicReference<String> nextResult = new AtomicReference<>();

        commands.submit(() -> { throw new IllegalStateException("gate unavailable"); },
                Runnable::run, (value, error) -> {
                    failure.set(error);
                    completed.countDown();
                });
        commands.submit(() -> "next", Runnable::run, (value, error) -> {
            nextResult.set(value);
            completed.countDown();
        });

        assertTrue(completed.await(2, TimeUnit.SECONDS));
        assertTrue(failure.get() instanceof IllegalStateException);
        assertEquals("next", nextResult.get());
        commands.close();
    }

    @Test public void preservesSubmissionOrderForProtocolStreamCommands() throws Exception {
        Mir2SessionCommandExecutor commands = new Mir2SessionCommandExecutor();
        java.util.List<Integer> order = java.util.Collections.synchronizedList(new java.util.ArrayList<>());
        CountDownLatch completed = new CountDownLatch(3);
        for (int i = 1; i <= 3; i++) {
            final int value = i;
            commands.submit(() -> {
                if (value == 1) Thread.sleep(40);
                order.add(value);
                return value;
            }, Runnable::run, (result, failure) -> {
                assertNull(failure);
                completed.countDown();
            });
        }
        assertTrue(completed.await(2, TimeUnit.SECONDS));
        assertEquals(java.util.Arrays.asList(1, 2, 3), order);
        commands.close();
    }

    @Test public void closeSuppressesCallbackForAnInterruptedInFlightCommand() throws Exception {
        Mir2SessionCommandExecutor commands = new Mir2SessionCommandExecutor();
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch exited = new CountDownLatch(1);
        java.util.concurrent.atomic.AtomicBoolean callbackCalled = new java.util.concurrent.atomic.AtomicBoolean();
        commands.submit(() -> {
            started.countDown();
            try {
                new CountDownLatch(1).await();
            } finally {
                exited.countDown();
            }
            return "late";
        }, Runnable::run, (value, failure) -> callbackCalled.set(true));
        assertTrue(started.await(2, TimeUnit.SECONDS));
        commands.close();
        assertTrue(exited.await(2, TimeUnit.SECONDS));
        assertFalse("closed view must not receive a late session callback", callbackCalled.get());
    }

    @Test public void closePreventsFurtherSubmissions() {
        Mir2SessionCommandExecutor commands = new Mir2SessionCommandExecutor();
        commands.close();
        assertTrue(commands.isClosed());
        try {
            commands.submit(() -> "late", Runnable::run, (value, failure) -> fail("callback must not run"));
            fail("closed executor must reject commands");
        } catch (IllegalStateException expected) {
            assertTrue(expected.getMessage().contains("closed"));
        }
    }
}
