package com.mir2.android.engine;

import static org.junit.Assert.assertArrayEquals;

import org.junit.Test;

public class Mir2EquipmentSlotResolverTest {
    @Test public void mapsSingleSlotEquipmentUsingDelphiStdMode() {
        assertArrayEquals(new int[]{Mir2EquipmentSlotResolver.WEAPON},
                Mir2EquipmentSlotResolver.slotsFor(5));
        assertArrayEquals(new int[]{Mir2EquipmentSlotResolver.DRESS},
                Mir2EquipmentSlotResolver.slotsFor(10));
        assertArrayEquals(new int[]{Mir2EquipmentSlotResolver.HELMET},
                Mir2EquipmentSlotResolver.slotsFor(15));
        assertArrayEquals(new int[]{Mir2EquipmentSlotResolver.NECKLACE},
                Mir2EquipmentSlotResolver.slotsFor(19));
        assertArrayEquals(new int[]{Mir2EquipmentSlotResolver.RIGHT_HAND},
                Mir2EquipmentSlotResolver.slotsFor(28));
        assertArrayEquals(new int[]{Mir2EquipmentSlotResolver.BOOTS},
                Mir2EquipmentSlotResolver.slotsFor(52));
        assertArrayEquals(new int[]{Mir2EquipmentSlotResolver.BELT},
                Mir2EquipmentSlotResolver.slotsFor(54));
    }

    @Test public void exposesBothSidesForRingsAndBracelets() {
        assertArrayEquals(new int[]{7, 8}, Mir2EquipmentSlotResolver.slotsFor(22));
        assertArrayEquals(new int[]{5, 6}, Mir2EquipmentSlotResolver.slotsFor(24));
    }

    @Test public void rejectsUnknownEquipmentModes() {
        assertArrayEquals(new int[0], Mir2EquipmentSlotResolver.slotsFor(0));
        assertArrayEquals(new int[0], Mir2EquipmentSlotResolver.slotsFor(99));
    }
}
