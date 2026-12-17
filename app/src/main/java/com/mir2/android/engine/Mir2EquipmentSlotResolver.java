package com.mir2.android.engine;

/** Delphi ClFunc.GetTakeOnPosition StdMode-to-equipment-slot mapping (1.70, 13 slots). */
public final class Mir2EquipmentSlotResolver {
    public static final int DRESS = 0;
    public static final int WEAPON = 1;
    public static final int RIGHT_HAND = 2;
    public static final int NECKLACE = 3;
    public static final int HELMET = 4;
    public static final int ARM_RING_LEFT = 5;
    public static final int ARM_RING_RIGHT = 6;
    public static final int RING_LEFT = 7;
    public static final int RING_RIGHT = 8;
    public static final int AMULET = 9;
    public static final int BELT = 10;
    public static final int BOOTS = 11;
    public static final int CHARM = 12;

    private Mir2EquipmentSlotResolver() { }

    /** Returns the valid slot choices; dual ring/bracelet items expose both sides. */
    public static int[] slotsFor(int stdMode) {
        switch (stdMode) {
            case 5: case 6: return new int[]{WEAPON};
            case 10: case 11: return new int[]{DRESS};
            case 15: case 16: return new int[]{HELMET};
            case 19: case 20: case 21: return new int[]{NECKLACE};
            case 22: case 23: return new int[]{RING_LEFT, RING_RIGHT};
            case 24: case 26: return new int[]{ARM_RING_LEFT, ARM_RING_RIGHT};
            case 28: case 29: case 30: return new int[]{RIGHT_HAND};
            case 25: case 51: return new int[]{AMULET};
            case 52: case 62: return new int[]{BOOTS};
            case 53: case 63: return new int[]{CHARM};
            case 54: case 64: return new int[]{BELT};
            default: return new int[0];
        }
    }
}
