package com.mir2.android.engine;

import org.junit.Test;
import static org.junit.Assert.*;

public class Mir2TouchZonesTest {
    @Test public void inventoryButtonHasIndependentLogicalBounds() {
        assertTrue(Mir2TouchZones.isBagButton(584f, 141f));
        assertTrue(Mir2TouchZones.isBagButton(538f, 110f));
        assertTrue(Mir2TouchZones.isBagButton(630f, 172f));
        assertFalse(Mir2TouchZones.isBagButton(584f, 109.9f));
        assertFalse(Mir2TouchZones.isBagButton(584f, 172.1f));
        assertFalse(Mir2TouchZones.isBagButton(Float.NaN, 141f));
    }

    @Test public void skillAndInteractionButtonsHaveIndependentLogicalBounds() {
        assertTrue(Mir2TouchZones.isSkillButton(584f, 281f));
        assertFalse(Mir2TouchZones.isSkillButton(584f, 313f));
        assertTrue(Mir2TouchZones.isInteractButton(584f, 211f));
        assertFalse(Mir2TouchZones.isInteractButton(584f, 243f));
        assertFalse(Mir2TouchZones.isSkillButton(Float.NaN, 281f));
        assertFalse(Mir2TouchZones.isInteractButton(584f, Float.POSITIVE_INFINITY));
        assertFalse(Mir2TouchZones.isSkillButton(584f, 211f));
        assertFalse(Mir2TouchZones.isInteractButton(584f, 281f));
    }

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
