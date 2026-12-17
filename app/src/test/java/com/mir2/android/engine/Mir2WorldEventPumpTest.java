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
        // A stopped receiver can be restarted, but start() during shutdown is ignored.
        pump.start();
        assertTrue(pump.isRunning());
        pump.close();

        assertFalse(pump.isRunning());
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
