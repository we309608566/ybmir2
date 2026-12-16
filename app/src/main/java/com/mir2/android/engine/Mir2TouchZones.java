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

    public static boolean isNpcButton(float logicalX, float logicalY) {
        return inside(logicalX, logicalY, 538f, 60f, 630f, 100f);
    }

    public static boolean isPickupButton(float logicalX, float logicalY) {
        return inside(logicalX, logicalY, 538f, 110f, 630f, 150f);
    }

    public static boolean isFireballButton(float logicalX, float logicalY) {
        return inside(logicalX, logicalY, 538f, 165f, 582f, 207f);
    }

    public static boolean isLightningButton(float logicalX, float logicalY) {
        return inside(logicalX, logicalY, 586f, 165f, 630f, 207f);
    }

    public static boolean isPoisonButton(float logicalX, float logicalY) {
        return inside(logicalX, logicalY, 538f, 213f, 582f, 255f);
    }

    public static boolean isHealButton(float logicalX, float logicalY) {
        return inside(logicalX, logicalY, 586f, 213f, 630f, 255f);
    }

    private static boolean inside(float x, float y, float left, float top, float right, float bottom) {
        return !Float.isNaN(x) && !Float.isInfinite(x)
                && !Float.isNaN(y) && !Float.isInfinite(y)
                && x >= left && x <= right && y >= top && y <= bottom;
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
