package com.mir2.android.engine;

import org.junit.Test;

import static org.junit.Assert.*;

public class Mir2SnapshotRefreshGateTest {
    @Test public void coalescesMultipleChangesIntoOneFollowUpSnapshot() {
        Mir2SnapshotRefreshGate gate = new Mir2SnapshotRefreshGate();
        assertTrue(gate.begin());
        assertFalse(gate.begin());
        assertFalse(gate.begin());
        assertTrue(gate.isPending());

        assertTrue(gate.complete());
        assertFalse(gate.isPending());
        assertTrue(gate.begin());
        assertFalse(gate.complete());
    }

    @Test public void failedSnapshotRetriesOnceWhenChangesArrivedInFlight() {
        Mir2SnapshotRefreshGate gate = new Mir2SnapshotRefreshGate();
        assertTrue(gate.begin());
        assertFalse(gate.begin());
        assertTrue(gate.fail());
        assertTrue(gate.begin());
        assertFalse(gate.fail());
        assertFalse(gate.isPending());
    }


    @Test public void expiredSnapshotReleasesGateForAnotherRequest() {
        Mir2SnapshotRefreshGate gate = new Mir2SnapshotRefreshGate();
        assertTrue(gate.begin(1000L));
        assertFalse(gate.expire(10999L, 10000L));
        assertTrue(gate.isPending());
        assertTrue(gate.expire(11000L, 10000L));
        assertFalse(gate.isPending());
        assertTrue(gate.begin(11001L));
        assertFalse(gate.complete());
    }

    @Test public void expiredSnapshotDiscardsDirtyFlagAndAllowsFreshSnapshot() {
        Mir2SnapshotRefreshGate gate = new Mir2SnapshotRefreshGate();
        assertTrue(gate.begin(2000L));
        assertFalse(gate.begin(3000L));
        assertTrue(gate.expire(12000L, 10000L));
        assertTrue(gate.begin(12001L));
        assertFalse(gate.complete());
    }

    @Test public void resetDiscardsPendingAndDirtyStateForNewWorld() {
        Mir2SnapshotRefreshGate gate = new Mir2SnapshotRefreshGate();
        assertTrue(gate.begin());
        assertFalse(gate.begin());
        gate.reset();
        assertFalse(gate.isPending());
        assertTrue(gate.begin());
        assertFalse(gate.complete());
    }
}
