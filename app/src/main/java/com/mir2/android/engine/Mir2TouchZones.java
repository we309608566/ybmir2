package com.mir2.android.engine;

/** Logical-canvas hit zones for mobile-only world controls. */
public final class Mir2TouchZones {
    private Mir2TouchZones() { }

    public static boolean isSkillButton(float logicalX, float logicalY) {
        return !Float.isNaN(logicalX) && !Float.isInfinite(logicalX)
                && !Float.isNaN(logicalY) && !Float.isInfinite(logicalY)
                && logicalX >= 538f && logicalX <= 630f
                && logicalY >= 250f && logicalY <= 312f;
    }

    public static boolean isInteractButton(float logicalX, float logicalY) {
        return !Float.isNaN(logicalX) && !Float.isInfinite(logicalX)
                && !Float.isNaN(logicalY) && !Float.isInfinite(logicalY)
                && logicalX >= 538f && logicalX <= 630f
                && logicalY >= 180f && logicalY <= 242f;
    }

    public static boolean isAttackButton(float logicalX, float logicalY) {
        return !Float.isNaN(logicalX) && !Float.isInfinite(logicalX)
                && !Float.isNaN(logicalY) && !Float.isInfinite(logicalY)
                && logicalX >= 538f && logicalX <= 630f
                && logicalY >= 320f && logicalY <= 382f;
    }

    public static boolean isSkillButton(float logicalX, float logicalY) {
        return Float.isFinite(logicalX) && Float.isFinite(logicalY)
                && logicalX >= 430f && logicalX <= 520f
                && logicalY >= 320f && logicalY <= 382f;
    }

    public static boolean isInteractButton(float logicalX, float logicalY) {
        return Float.isFinite(logicalX) && Float.isFinite(logicalY)
                && logicalX >= 430f && logicalX <= 520f
                && logicalY >= 400f && logicalY <= 462f;
    }

    public static boolean isRunToggle(float logicalX, float logicalY) {
        return !Float.isNaN(logicalX) && !Float.isInfinite(logicalX)
                && !Float.isNaN(logicalY) && !Float.isInfinite(logicalY)
                && logicalX >= 538f && logicalX <= 630f
                && logicalY >= 400f && logicalY <= 462f;
    }
}
