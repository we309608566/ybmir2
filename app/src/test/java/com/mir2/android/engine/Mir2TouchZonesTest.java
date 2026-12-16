package com.mir2.android.engine;

import org.junit.Test;
import static org.junit.Assert.*;

public class Mir2TouchZonesTest {
    @Test public void acceptsAttackButtonLogicalCanvasBounds() {
        assertTrue(Mir2TouchZones.isAttackButton(538f, 320f));
        assertTrue(Mir2TouchZones.isAttackButton(630f, 382f));
        assertTrue(Mir2TouchZones.isAttackButton(584f, 351f));
    }

    @Test public void rejectsPointsOutsideAttackButtonAndNonFiniteCoordinates() {
        assertFalse(Mir2TouchZones.isAttackButton(537.99f, 351f));
        assertFalse(Mir2TouchZones.isAttackButton(630.01f, 351f));
        assertFalse(Mir2TouchZones.isAttackButton(584f, 319.99f));
        assertFalse(Mir2TouchZones.isAttackButton(584f, 382.01f));
        assertFalse(Mir2TouchZones.isAttackButton(Float.NaN, 351f));
        assertFalse(Mir2TouchZones.isAttackButton(584f, Float.NEGATIVE_INFINITY));
    }

    @Test public void acceptsRunToggleLogicalCanvasBounds() {
        assertTrue(Mir2TouchZones.isRunToggle(538f, 400f));
        assertTrue(Mir2TouchZones.isRunToggle(630f, 462f));
        assertTrue(Mir2TouchZones.isRunToggle(584f, 431f));
    }

    @Test public void rejectsPointsOutsideRunToggleAndNonFiniteCoordinates() {
        assertFalse(Mir2TouchZones.isRunToggle(537.99f, 431f));
        assertFalse(Mir2TouchZones.isRunToggle(630.01f, 431f));
        assertFalse(Mir2TouchZones.isRunToggle(584f, 399.99f));
        assertFalse(Mir2TouchZones.isRunToggle(584f, 462.01f));
        assertFalse(Mir2TouchZones.isRunToggle(Float.NaN, 431f));
        assertFalse(Mir2TouchZones.isRunToggle(584f, Float.POSITIVE_INFINITY));
    }
}
