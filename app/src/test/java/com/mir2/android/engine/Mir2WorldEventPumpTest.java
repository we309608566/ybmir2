package com.mir2.android.engine;

import org.junit.Test;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.*;

public class Mir2WorldEventPumpTest {
    @Test public void localWorldSessionPollsOnWorkerAndStopsCleanly() throws Exception {
        Mir2MockLoginSession session = new Mir2MockLoginSession();
        assertTrue(session.submitLogin(Mir2MockLoginSession.DEFAULT_ACCOUNT,
                Mir2MockLoginSession.DEFAULT_PASSWORD));
        assertTrue(session.selectServer(0));
        assertTrue(session.selectCharacter(session.characters().get(0).id));
        assertTrue(session.enterWorld());

        AtomicInteger eventCallbacks = new AtomicInteger();
        AtomicInteger failureCallbacks = new AtomicInteger();
        Mir2WorldEventPump pump = new Mir2WorldEventPump(session, Runnable::run,
                new Mir2WorldEventPump.Listener() {
                    @Override public void onEvents(List<Mir2SessionResponse> events) {
                        eventCallbacks.incrementAndGet();
                    }
                    @Override public void onFailure(IOException failure) {
                        failureCallbacks.incrementAndGet();
                    }
                }, 25);

        pump.start();
        pump.start();
        assertTrue(pump.isRunning());
        pump.close();

        assertFalse(pump.isRunning());
        // A fully stopped receiver can be restarted cleanly.
        pump.start();
        assertTrue(pump.isRunning());
        pump.close();

        assertFalse(pump.isRunning());
        // Exercise repeated start/stop races; close must leave no stale worker.
        for (int i = 0; i < 20; i++) {
            pump.start();
            pump.close();
            assertFalse(pump.isRunning());
        }
        assertEquals(0, eventCallbacks.get());
        assertEquals(0, failureCallbacks.get());
        session.close();
    }

    @Test public void rejectsInvalidPollTimeoutAndMissingDependencies() {
        Mir2MockLoginSession session = new Mir2MockLoginSession();
        try {
            new Mir2WorldEventPump(session, Runnable::run, new Mir2WorldEventPump.Listener() {
                @Override public void onEvents(List<Mir2SessionResponse> events) { }
                @Override public void onFailure(IOException failure) { }
            }, 0);
            fail("zero poll timeout must be rejected");
        } catch (IllegalArgumentException expected) { }
        try {
            new Mir2WorldEventPump(session, null, new Mir2WorldEventPump.Listener() {
                @Override public void onEvents(List<Mir2SessionResponse> events) { }
                @Override public void onFailure(IOException failure) { }
            }, 25);
            fail("missing callback executor must be rejected");
        } catch (IllegalArgumentException expected) { }
        session.close();
    }
}
